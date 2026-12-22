package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.*
import com.example.ui.viewmodel.MovieViewModel
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CineflixAppSettings(
    viewModel: MovieViewModel,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToWatchlist: () -> Unit = {},
    onNavigateToManageCategories: () -> Unit = {},
    onNavigateToDownloads: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    var showLoginForm by remember { mutableStateOf(false) }
    var showMxNoLoginDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var showCineflixAccount by remember { mutableStateOf(false) }
    val cineflixUser = rememberCineflixUser()
    if (showCineflixAccount) {
        CineflixAccountPage(firstRun = false, onClose = { showCineflixAccount = false })
        return
    }
    val enginePrefs = remember(context) { com.example.data.preferences.PreferencesManager(context) }
    var selectedEngine by remember { mutableStateOf(enginePrefs.playbackEngine) }
    var showEnginePicker by remember { mutableStateOf(false) }
    if (showEnginePicker) {
        AlertDialog(
            onDismissRequest = { showEnginePicker = false },
            title = { Text("Playback Engine") },
            text = {
                Column {
                    listOf("legacy" to "CineFlix Legacy Player", "current" to "CineFlix New Player").forEach { (id, name) ->
                        Row(Modifier.fillMaxWidth().clickable {
                            enginePrefs.playbackEngine = id
                            selectedEngine = id
                            showEnginePicker = false
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedEngine == id, onClick = null)
                            Column(Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.Medium)
                                Text(if (id == "legacy") "Old engine profile · Direct HTTP" else "Current engine · Media cache", fontSize = 12.sp)
                            }
                        }
                    }
                    Text("Applies when you reopen the player.", fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showEnginePicker = false }) { Text("Close") } }
        )
    }
    var showPlaybackDiagnostics by remember { mutableStateOf(false) }
    if (showPlaybackDiagnostics) {
        com.example.ui.player.CineflixDiagnosticsPage(onBack = { showPlaybackDiagnostics = false })
        return
    }
    var showAdultPin by remember { mutableStateOf(false) }
    var adultPinCreated by remember { mutableStateOf(com.example.util.AdultPinStore(context).hasPin) }
    if (showAdultPin) AdultPinDialog(manage = true, onDismiss = { showAdultPin = false }, onSuccess = {
        adultPinCreated = true
        viewModel.lockAdultCategory()
        showAdultPin = false
        Toast.makeText(context, "PIN saved", Toast.LENGTH_SHORT).show()
    })
    val history by viewModel.historyList.collectAsState()
    val favorites by viewModel.favoritesList.collectAsState()

    val groupedHistory = remember(history) {
        history.groupBy { it.subjectId }.map { it.value.first() }
    }

    LaunchedEffect(viewModel.isLoggedIn, viewModel.isAniFam) {
        if (viewModel.isLoggedIn) {
            viewModel.checkUserSession()
            showLoginForm = false
            if (viewModel.isAniFam) {
                viewModel.syncAniFamHistory()
            }
        }
    }

    BackHandler(enabled = showLoginForm) {
        showLoginForm = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDark)
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        if (viewModel.isLoggedIn || !showLoginForm) {
            val user = viewModel.currentUserProfile
            var showEditNicknameDialog by remember { mutableStateOf(false) }
            var editNickname by remember { mutableStateOf(user?.nickname ?: "") }

            val photoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
            ) { uri: android.net.Uri? ->
                if (uri != null) {
                    try {
                        val inputStream = context.contentResolver.openInputStream(uri)
                        val bytes = inputStream?.readBytes()
                        if (bytes != null) {
                            viewModel.uploadAvatarAndModifyProfile(
                                nickname = user?.nickname ?: "",
                                imageBytes = bytes,
                                onSuccess = {
                                    Toast.makeText(context, "Avatar updated", Toast.LENGTH_SHORT).show()
                                },
                                onError = { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Failed to load image: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            if (showMxNoLoginDialog) {
                AlertDialog(
                    onDismissRequest = { showMxNoLoginDialog = false },
                    containerColor = ObsidianCard,
                    title = {
                        Text(
                            text = "Not Supported",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Image(
                            painter = painterResource(id = R.drawable.img_mx_cat_1),
                            contentDescription = "Not Supported",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { showMxNoLoginDialog = false },
                            colors = ButtonDefaults.buttonColors(containerColor = CinematicRed)
                        ) {
                            Text("Got It", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            if (showEditNicknameDialog && viewModel.isLoggedIn) {
                AlertDialog(
                    onDismissRequest = { showEditNicknameDialog = false },
                    title = { Text("Edit Nickname", color = TextPrimary, fontWeight = FontWeight.Bold) },
                    text = {
                        OutlinedTextField(
                            value = editNickname,
                            onValueChange = { editNickname = it },
                            label = { Text("Nickname") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = CinematicRed,
                                unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f)
                            )
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.updateProfile(
                                    nickname = editNickname,
                                    avatar = user?.avatar ?: "",
                                    onSuccess = {
                                        Toast.makeText(context, "Nickname updated", Toast.LENGTH_SHORT).show()
                                        showEditNicknameDialog = false
                                    },
                                    onError = { err ->
                                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinematicRed)
                        ) {
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEditNicknameDialog = false }) {
                            Text("Cancel", color = TextSecondary)
                        }
                    },
                    containerColor = ObsidianCard
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) }
                    Text("App Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                // The CineFlix account is separate from the content provider session.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ObsidianCard)
                    .clickable { showCineflixAccount = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cineflixUser?.displayName ?: "CineFlix account", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(cineflixUser?.email ?: "Sign in with Google or email", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Account", tint = TextSecondary)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ObsidianCard)
                    .clickable { showPlaybackDiagnostics = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Playback Diagnostics", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("DNS, startup time, speed and buffering", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Open diagnostics", tint = TextSecondary)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ObsidianCard)
                    .clickable { showEnginePicker = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Playback Engine", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(if (selectedEngine == "legacy") "CineFlix Legacy Player" else "CineFlix New Player", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = "Select engine", tint = TextSecondary)
                }
                Spacer(Modifier.height(12.dp))
                // Section 1: Existing provider profile (separate from CineFlix login)
                Text("MovieBox profile", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (viewModel.isLoggedIn) {
                                editNickname = user?.nickname ?: ""
                                showEditNicknameDialog = true
                            } else if (viewModel.isMxPlayer) {
                                showMxNoLoginDialog = true
                            } else {
                                showLoginForm = true
                            }
                        },
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Avatar Circle
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF222538))
                                .clickable {
                                    if (viewModel.isLoggedIn) {
                                        photoPickerLauncher.launch("image/*")
                                    } else if (viewModel.isMxPlayer) {
                                        showMxNoLoginDialog = true
                                    } else {
                                        showLoginForm = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val localAvatar = remember(user?.avatar, viewModel.isAniFam) {
                                if (viewModel.isAniFam) {
                                    val file = java.io.File(context.filesDir, "anifam_avatar.jpg")
                                    if (file.exists() && file.length() > 0) file else user?.avatar
                                } else {
                                    val file = java.io.File(context.filesDir, "moviebox_avatar.jpg")
                                    val legacy = java.io.File(context.filesDir, "avatar.jpg")
                                    if (file.exists() && file.length() > 0) file 
                                    else if (legacy.exists() && legacy.length() > 0) legacy 
                                    else user?.avatar
                                }
                            }
                            if (viewModel.isLoggedIn && (!user?.avatar.isNullOrEmpty() || (localAvatar is java.io.File && localAvatar.exists()))) {
                                AsyncImage(
                                    model = localAvatar,
                                    contentDescription = "Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_default_avatar),
                                    contentDescription = "Default Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        // Nickname and status
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (viewModel.isLoggedIn && !user?.nickname.isNullOrEmpty()) user!!.nickname else "Guest User",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            if (viewModel.isLoggedIn) {
                                Text(
                                    text = "ID: ${if (!user?.userId.isNullOrEmpty()) user!!.userId else "00000000"}",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            } else {
                                Text(
                                    text = "Sync history, favorites & settings",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (!viewModel.isLoggedIn) {
                            Button(
                                onClick = {
                                    if (viewModel.isMxPlayer) {
                                        showMxNoLoginDialog = true
                                    } else {
                                        showLoginForm = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Log In", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit Profile",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("My List", Icons.Filled.Bookmark, onNavigateToWatchlist),
                        Triple("History", Icons.Filled.History, onNavigateToHistory),
                        Triple("Downloads", Icons.Filled.Download, onNavigateToDownloads)).forEach { (label, icon, action) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(ObsidianCard)
                            .clickable(onClick = action).padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(label, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("PRIVACY & SECURITY", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(ObsidianCard)
                    .clickable { showAdultPin = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("18+ PIN", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(if (adultPinCreated) "PIN enabled · Change PIN" else "Create 4-digit PIN", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary)
                }
                Spacer(Modifier.height(18.dp))

                // Section Label: MEDIA LIBRARY
                Text(
                    text = "MEDIA LIBRARY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )

                // Group 1: Media Library Card (Watch History + Watchlist)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Watch History Row
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToHistory() }
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = "Watch History",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Watch History",
                                                fontSize = 15.sp,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (groupedHistory.isNotEmpty()) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "${groupedHistory.size}",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (groupedHistory.isNotEmpty()) "${groupedHistory.size} recently watched" else "View your watch history and progress",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // History Posters Carousel
                            if (groupedHistory.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(groupedHistory.take(5)) { item ->
                                        Box(
                                            modifier = Modifier
                                                .width(96.dp)
                                                .height(54.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF222538))
                                                .clickable { onNavigateToHistory() }
                                        ) {
                                            AsyncImage(
                                                model = item.poster,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                                                            startY = 25f
                                                        )
                                                    )
                                            )
                                            Text(
                                                text = item.name,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // My Watchlist Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToWatchlist() }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = "My Watchlist",
                                    tint = CinematicRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "My Watchlist",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (favorites.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .background(CinematicRed.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "${favorites.size}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CinematicRed
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (favorites.isNotEmpty()) "${favorites.size} saved" else "View your saved movies & series",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: PREFERENCES
                Text(
                    text = "PREFERENCES",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )

                // Group 2: Content & Feed Preferences (Location + Manage Categories + Manage Providers)
                var showLocationDialog by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!viewModel.isMxPlayer) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        // Preferences: Watch Together (W2G) for AniFam, Location for MovieBox
                        if (viewModel.isAniFam) {
                            var showW2GScreen by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.loadPublicW2GRooms()
                                        showW2GScreen = true
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Groups,
                                        contentDescription = "Watch Together",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Watch Together (W2G)",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Browse live rooms & join party",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            if (showW2GScreen) {
                                WatchTogetherHubDialog(
                                    viewModel = viewModel,
                                    onDismiss = { showW2GScreen = false }
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        } else if (false && viewModel.isMovieBox) {
                            // Location Selection Row (MovieBox only - hidden while MovieBox enforces IP-based region)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLocationDialog = true }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = "Location",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Location",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = when (viewModel.customCountryIso.lowercase()) {
                                                "us" -> "United States"
                                                "au" -> "Australia"
                                                "de" -> "Germany"
                                                "nl" -> "Netherlands"
                                                "fr" -> "France"
                                                "it" -> "Italy"
                                                "mx" -> "Mexico"
                                                "id" -> "Indonesia"
                                                "ph" -> "Philippines"
                                                "my" -> "Malaysia"
                                                "br" -> "Brazil"
                                                "ru" -> "Russia"
                                                "ke" -> "Kenya"
                                                "ng" -> "Nigeria"
                                                "ci" -> "Cote D'Ivoire"
                                                "dz" -> "Algeria"
                                                "pk" -> "Pakistan"
                                                "bd" -> "Bangladesh"
                                                else -> "India"
                                            },
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        if (!viewModel.isMxPlayer) {
                            // Manage Categories Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToManageCategories() }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.List,
                                        contentDescription = "Manage Categories",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Manage Categories",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Add or remove Home Feed tabs",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        // Download Preferences Row inside PREFERENCES
                        val downloadPrefs = remember { com.example.data.preferences.PreferencesManager(context) }
                        var showDownloadPrefsDialog by remember { mutableStateOf(false) }
                        var downloadStorageMode by remember { mutableStateOf(downloadPrefs.downloadStorageMode) }
                        val sdCardDir = remember {
                            val extDirs = context.getExternalFilesDirs(android.os.Environment.DIRECTORY_MOVIES)
                            if (extDirs != null && extDirs.size > 1) {
                                (1 until extDirs.size).mapNotNull { extDirs[it] }.firstOrNull {
                                    android.os.Environment.getExternalStorageState(it) == android.os.Environment.MEDIA_MOUNTED
                                }
                            } else null
                        }
                        val storageLabel = if (downloadStorageMode == "sdcard" && sdCardDir != null) "SD Card" else "Phone Storage"

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDownloadPrefsDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Download",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${viewModel.maxParallelDownloads} parallel • $storageLabel",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (showDownloadPrefsDialog) {
                            fun formatFreeGb(dir: java.io.File?): String {
                                if (dir == null) return ""
                                return try {
                                    val stat = android.os.StatFs(dir.absolutePath)
                                    val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
                                    String.format("%.1f GB free", freeGb)
                                } catch (_: Exception) {
                                    ""
                                }
                            }
                            val internalDir = remember {
                                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
                                    ?: context.filesDir
                            }
                            val internalFree = remember { formatFreeGb(internalDir) }
                            val sdFree = remember(sdCardDir) { formatFreeGb(sdCardDir) }

                            AlertDialog(
                                onDismissRequest = { showDownloadPrefsDialog = false },
                                containerColor = ObsidianCard,
                                shape = RoundedCornerShape(20.dp),
                                title = {
                                    Text(
                                        text = "Download Preferences",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                },
                                text = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        // Parallel Downloads
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CallSplit,
                                                contentDescription = "Parallel downloads",
                                                tint = TextPrimary,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .rotate(180f)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "Parallel downloads",
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Items downloaded in parallel",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Slider(
                                                value = viewModel.maxParallelDownloads.toFloat(),
                                                onValueChange = { viewModel.setParallelDownloads(it.toInt()) },
                                                valueRange = 1f..10f,
                                                steps = 8,
                                                modifier = Modifier.weight(1f),
                                                colors = SliderDefaults.colors(
                                                    thumbColor = CinematicRed,
                                                    activeTrackColor = CinematicRed,
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                                    activeTickColor = Color.White.copy(alpha = 0.5f),
                                                    inactiveTickColor = Color.White.copy(alpha = 0.2f)
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(CinematicRed.copy(alpha = 0.16f))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${viewModel.maxParallelDownloads}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }

                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )

                                        // Concurrent Connections
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MergeType,
                                                contentDescription = "Concurrent connections",
                                                tint = TextPrimary,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .rotate(180f)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "Concurrent connections",
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Connections per download",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Slider(
                                                value = viewModel.maxConcurrentConnections.toFloat(),
                                                onValueChange = { viewModel.setConcurrentConnections(it.toInt()) },
                                                valueRange = 1f..32f,
                                                steps = 30,
                                                modifier = Modifier.weight(1f),
                                                colors = SliderDefaults.colors(
                                                    thumbColor = CinematicRed,
                                                    activeTrackColor = CinematicRed,
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                                    activeTickColor = Color.White.copy(alpha = 0.4f),
                                                    inactiveTickColor = Color.White.copy(alpha = 0.15f)
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(CinematicRed.copy(alpha = 0.16f))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${viewModel.maxConcurrentConnections}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }

                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )

                                        // Download Location
                                        Text(
                                            text = "Download Location",
                                            fontSize = 13.sp,
                                            color = TextSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )

                                        val isPhoneSelected = downloadStorageMode != "sdcard" || sdCardDir == null
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isPhoneSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                                .clickable {
                                                    downloadStorageMode = "internal"
                                                    downloadPrefs.downloadStorageMode = "internal"
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = isPhoneSelected,
                                                onClick = {
                                                    downloadStorageMode = "internal"
                                                    downloadPrefs.downloadStorageMode = "internal"
                                                },
                                                colors = RadioButtonDefaults.colors(
                                                    selectedColor = CinematicRed,
                                                    unselectedColor = TextSecondary
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column {
                                                Text(
                                                    text = "Phone Storage",
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isPhoneSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                                val sub = if (internalFree.isNotEmpty()) "Movies/CineFlix ($internalFree)" else "Movies/CineFlix"
                                                Text(sub, color = TextSecondary, fontSize = 11.sp)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))

                                        val isSdSelected = downloadStorageMode == "sdcard" && sdCardDir != null
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSdSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                                .clickable(enabled = sdCardDir != null) {
                                                    downloadStorageMode = "sdcard"
                                                    downloadPrefs.downloadStorageMode = "sdcard"
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = isSdSelected,
                                                enabled = sdCardDir != null,
                                                onClick = {
                                                    if (sdCardDir != null) {
                                                        downloadStorageMode = "sdcard"
                                                        downloadPrefs.downloadStorageMode = "sdcard"
                                                    }
                                                },
                                                colors = RadioButtonDefaults.colors(
                                                    selectedColor = CinematicRed,
                                                    unselectedColor = TextSecondary
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column {
                                                Text(
                                                    text = if (sdCardDir != null) "SD Card" else "SD Card (Not detected)",
                                                    color = if (sdCardDir != null) TextPrimary else TextSecondary.copy(alpha = 0.5f),
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSdSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                                Text(
                                                    text = if (sdCardDir != null) {
                                                        if (sdFree.isNotEmpty()) "External SD ($sdFree)" else "External SD Storage"
                                                    } else {
                                                        "Insert an SD card to store downloads externally"
                                                    },
                                                    color = TextSecondary.copy(alpha = if (sdCardDir != null) 1f else 0.6f),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showDownloadPrefsDialog = false }) {
                                        Text("Done", color = CinematicRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            )
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Player Preferences Row inside PREFERENCES
                        var showPlayerPrefsDialog by remember { mutableStateOf(false) }
                        var skipIntroEnabled by remember { mutableStateOf(downloadPrefs.skipIntroEnabled) }
                        var nextEpTimingMode by remember { mutableStateOf(downloadPrefs.nextEpisodeTimingMode) }
                        var nextEpCustomMins by remember { mutableStateOf(downloadPrefs.nextEpisodeCustomMinutes) }
                        val nextEpSummary = when (nextEpTimingMode) {
                            "from_start" -> "Next Ep: From Start"
                            "custom" -> "Next Ep: Last ${nextEpCustomMins}m"
                            else -> "Next Ep: Last 5m"
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPlayerPrefsDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Player",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Player",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Skip Intro: ${if (skipIntroEnabled) "On" else "Off"} • $nextEpSummary",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (showPlayerPrefsDialog) {
                            AlertDialog(
                                onDismissRequest = { showPlayerPrefsDialog = false },
                                containerColor = ObsidianCard,
                                shape = RoundedCornerShape(20.dp),
                                title = {
                                    Text(
                                        text = "Player Preferences",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                },
                                text = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        // Skip Intro Toggle
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (skipIntroEnabled) CinematicRed.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
                                                .clickable {
                                                    skipIntroEnabled = !skipIntroEnabled
                                                    downloadPrefs.skipIntroEnabled = skipIntroEnabled
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                                Text(
                                                    text = "Skip Intro Button",
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Show Skip Intro on supported episodes",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                            Switch(
                                                checked = skipIntroEnabled,
                                                onCheckedChange = {
                                                    skipIntroEnabled = it
                                                    downloadPrefs.skipIntroEnabled = it
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Color.White,
                                                    checkedTrackColor = CinematicRed
                                                )
                                            )
                                        }

                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(vertical = 12.dp)
                                        )

                                        Text(
                                            text = "Next Episode Button Timing",
                                            fontSize = 13.sp,
                                            color = TextSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )

                                        val timingOptions = listOf(
                                            Triple("ending_5m", "Ending 5 min", "Show during the last 5 minutes"),
                                            Triple("from_start", "From start", "Always show from the start of episode"),
                                            Triple("custom", "Custom", "Choose custom minutes before end")
                                        )

                                        timingOptions.forEach { (modeId, title, desc) ->
                                            val isSelected = nextEpTimingMode == modeId
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 2.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                                    .clickable {
                                                        nextEpTimingMode = modeId
                                                        downloadPrefs.nextEpisodeTimingMode = modeId
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(
                                                    selected = isSelected,
                                                    onClick = {
                                                        nextEpTimingMode = modeId
                                                        downloadPrefs.nextEpisodeTimingMode = modeId
                                                    },
                                                    colors = RadioButtonDefaults.colors(
                                                        selectedColor = CinematicRed,
                                                        unselectedColor = TextSecondary
                                                    )
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Column {
                                                    Text(
                                                        text = title,
                                                        color = TextPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                    Text(desc, color = TextSecondary, fontSize = 11.sp)
                                                }
                                            }
                                        }

                                        if (nextEpTimingMode == "custom") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp, start = 8.dp, end = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Slider(
                                                    value = nextEpCustomMins.toFloat(),
                                                    onValueChange = {
                                                        val v = it.toInt()
                                                        nextEpCustomMins = v
                                                        downloadPrefs.nextEpisodeCustomMinutes = v
                                                    },
                                                    valueRange = 1f..15f,
                                                    steps = 13,
                                                    modifier = Modifier.weight(1f),
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = CinematicRed,
                                                        activeTrackColor = CinematicRed,
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                                                    )
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(CinematicRed.copy(alpha = 0.16f))
                                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${nextEpCustomMins}m",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showPlayerPrefsDialog = false }) {
                                        Text("Done", color = CinematicRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            )
                        }


                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: NETWORK
                Text(
                    text = "NETWORK",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )

                val prefs = remember { com.example.data.preferences.PreferencesManager(context) }
                var selectedDohId by remember { mutableStateOf(prefs.dohProvider) }
                var customDohInput by remember { mutableStateOf(prefs.dohCustomUrl) }
                var showDohDialog by remember { mutableStateOf(false) }

                val effectiveDoh by com.example.data.network.AppDohDns.effectiveProvider.collectAsState()
                val currentDohOption = com.example.data.network.DohProviderOption.fromId(selectedDohId)
                val currentDohLabel = if (currentDohOption == com.example.data.network.DohProviderOption.AUTO) {
                    "Automatic · ${effectiveDoh.displayName}"
                } else if (currentDohOption == com.example.data.network.DohProviderOption.CUSTOM && customDohInput.isNotBlank()) {
                    "Custom (${customDohInput.removePrefix("https://").substringBefore("/")})"
                } else {
                    currentDohOption.displayName
                }

                if (showDohDialog) {
                    var tempSelectedId by remember { mutableStateOf(selectedDohId) }
                    var tempCustomUrl by remember { mutableStateOf(customDohInput) }
                    var isTestingDns by remember { mutableStateOf(false) }
                    var dnsSpeedResults by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
                    val dnsScope = rememberCoroutineScope()
                    val fastestDohId = remember(dnsSpeedResults) {
                        dnsSpeedResults
                            .filter { it.key != com.example.data.preferences.PreferencesManager.DOH_OFF && it.value != null }
                            .minByOrNull { it.value!! }
                            ?.key
                    }

                    AlertDialog(
                        onDismissRequest = { showDohDialog = false },
                        containerColor = ObsidianCard,
                        shape = RoundedCornerShape(20.dp),
                        title = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "DNS over HTTPS",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                                TextButton(
                                    enabled = !isTestingDns,
                                    onClick = {
                                        isTestingDns = true
                                        dnsScope.launch {
                                            val results = com.example.data.network.AppDohDns.benchmarkProviders(tempCustomUrl)
                                            dnsSpeedResults = results
                                            isTestingDns = false
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    if (isTestingDns) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            color = CinematicRed,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Testing...", color = CinematicRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Speed,
                                            contentDescription = "Test DNS Speed",
                                            tint = CinematicRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Test Speed", color = CinematicRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Automatic uses cached DNS and compares Cloudflare and Google in the background. Manual options remain available.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                com.example.data.network.DohProviderOption.entries.forEach { option ->
                                    val isSelected = tempSelectedId == option.id
                                    val hasResult = dnsSpeedResults.containsKey(option.id)
                                    val latencyMs = dnsSpeedResults[option.id]
                                    val isFastest = fastestDohId == option.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                            .clickable { tempSelectedId = option.id }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { tempSelectedId = option.id },
                                            colors = RadioButtonDefaults.colors(
                                                selectedColor = CinematicRed,
                                                unselectedColor = TextSecondary
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = option.displayName,
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                                if (isFastest) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "FASTEST",
                                                        color = Color(0xFF4CAF50),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .background(Color(0xFF4CAF50).copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (option == com.example.data.network.DohProviderOption.AUTO && currentDohOption == option) "Active: ${effectiveDoh.displayName}" else option.subtitle,
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (hasResult && !(option == com.example.data.network.DohProviderOption.CUSTOM && tempCustomUrl.isBlank() && latencyMs == null)) {
                                            val badgeColor = when {
                                                latencyMs == null -> Color(0xFFEF5350)
                                                latencyMs <= 80L -> Color(0xFF4CAF50)
                                                latencyMs <= 180L -> Color(0xFFFFB74D)
                                                else -> Color(0xFFEF5350)
                                            }
                                            val badgeText = if (latencyMs != null) "${latencyMs} ms" else "Failed"
                                            Text(
                                                text = badgeText,
                                                color = badgeColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .background(badgeColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (tempSelectedId == com.example.data.preferences.PreferencesManager.DOH_CUSTOM) {
                                    OutlinedTextField(
                                        value = tempCustomUrl,
                                        onValueChange = { tempCustomUrl = it },
                                        label = { Text("Custom DoH URL", color = TextSecondary, fontSize = 12.sp) },
                                        placeholder = { Text("https://dns.example.com/dns-query", color = TextSecondary.copy(alpha = 0.5f), fontSize = 12.sp) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = CinematicRed,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                            cursorColor = CinematicRed
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val trimmedUrl = tempCustomUrl.trim()
                                    if (tempSelectedId == com.example.data.preferences.PreferencesManager.DOH_CUSTOM && !trimmedUrl.startsWith("https://", ignoreCase = true)) {
                                        android.widget.Toast.makeText(context, "Enter a valid https:// DoH URL", android.widget.Toast.LENGTH_SHORT).show()
                                        return@TextButton
                                    }
                                    prefs.dohProvider = tempSelectedId
                                    prefs.dohCustomUrl = trimmedUrl
                                    com.example.data.network.AppDohDns.reload(prefs)
                                    selectedDohId = tempSelectedId
                                    customDohInput = trimmedUrl
                                    showDohDialog = false
                                }
                            ) {
                                Text("Save", color = CinematicRed, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDohDialog = false }) {
                                Text("Cancel", color = TextSecondary)
                            }
                        }
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDohDialog = true }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Dns,
                            contentDescription = "DNS over HTTPS",
                            tint = CinematicRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DNS over HTTPS (DoH)",
                                fontSize = 15.sp,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = currentDohLabel,
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Select DNS",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: ABOUT & COMMUNITY
                Text(
                    text = "ABOUT & COMMUNITY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )

                // Group 3: Community & Updates
                var showSettingsTelegramDialog by remember { mutableStateOf(false) }

                if (showSettingsTelegramDialog) {
                    TelegramJoinDialog(
                        onDismiss = { showSettingsTelegramDialog = false },
                        telegramUrl = "https://t.me/cineflixhg"
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {

                        // Join Telegram Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSettingsTelegramDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Send,
                                    contentDescription = "Telegram",
                                    tint = Color(0xFF0EA2DE),
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(-25f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Join Telegram Channel",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Get early access, requests & updates",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Official Website Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    try {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse("https://cineflixbd.net/")
                                        )
                                        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    } catch (_: Exception) { }
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = "Website",
                                tint = CinematicRed,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Official Website",
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Visit cineflixbd.net",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Check for Updates Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !viewModel.isCheckingUpdate) {
                                    viewModel.checkForUpdates(isManualCheck = true) { hasUpdate, message ->
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = "Check for Updates",
                                    tint = CinematicRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Check for Updates",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val appVersion = remember {
                                        try {
                                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.8"
                                        } catch (e: Exception) { "4.8" }
                                    }
                                    Text(
                                        text = if (viewModel.isCheckingUpdate) "Checking latest version..." else "Current: v$appVersion",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            if (viewModel.isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = CinematicRed,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Check",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }



                if (showLocationDialog) {
                    AlertDialog(
                        onDismissRequest = { showLocationDialog = false },
                        title = { Text("Select Region", color = TextPrimary, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                val regions = listOf(
                                    Triple("40401", "in", "India"),
                                    Triple("90101", "us", "United States"),
                                    Triple("50501", "au", "Australia"),
                                    Triple("26201", "de", "Germany"),
                                    Triple("20408", "nl", "Netherlands"),
                                    Triple("20801", "fr", "France"),
                                    Triple("22201", "it", "Italy"),
                                    Triple("334020", "mx", "Mexico"),
                                    Triple("51010", "id", "Indonesia"),
                                    Triple("51502", "ph", "Philippines"),
                                    Triple("50212", "my", "Malaysia"),
                                    Triple("72402", "br", "Brazil"),
                                    Triple("25001", "ru", "Russia"),
                                    Triple("63902", "ke", "Kenya"),
                                    Triple("62120", "ng", "Nigeria"),
                                    Triple("61203", "ci", "Cote D'Ivoire"),
                                    Triple("60301", "dz", "Algeria"),
                                    Triple("41001", "pk", "Pakistan"),
                                    Triple("47001", "bd", "Bangladesh")
                                )
                                regions.forEach { reg ->
                                    val isSelected = viewModel.customMcc == reg.first && viewModel.customCountryIso == reg.second
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.applyCustomSandbox(reg.first, reg.second)
                                                showLocationDialog = false
                                            }
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = {
                                                viewModel.applyCustomSandbox(reg.first, reg.second)
                                                showLocationDialog = false
                                            },
                                            colors = RadioButtonDefaults.colors(selectedColor = CinematicRed)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(reg.third, color = TextPrimary, fontSize = 16.sp)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showLocationDialog = false }) {
                                Text("Close", color = TextSecondary)
                            }
                        },
                        containerColor = ObsidianCard
                    )
                }


                Spacer(modifier = Modifier.height(28.dp))

                // Sign Out Button (if logged in)
                if (viewModel.isLoggedIn) {
                    Button(
                        onClick = {
                            viewModel.logoutUser {
                                Toast.makeText(context, "Logged out successfully", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .align(Alignment.CenterHorizontally)
                            .height(48.dp)
                            .testTag("logout_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Filled.ExitToApp, contentDescription = "Log Out")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }

                Spacer(modifier = Modifier.height(80.dp))
            }
        } else {
            AuthSheet(viewModel = viewModel, onDismiss = { showLoginForm = false })
        }
    }
}

@Composable
fun WatchTogetherHubDialog(
    viewModel: MovieViewModel,
    onDismiss: () -> Unit
) {
    var showJoinCodeDialog by remember { mutableStateOf(false) }
    var showAuthSheet by remember { mutableStateOf(false) }
    var inputCode by remember { mutableStateOf("") }
    var joinError by remember { mutableStateOf<String?>(null) }
    var isJoining by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(viewModel.isLoggedIn) {
        if (viewModel.isLoggedIn) {
            showAuthSheet = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ObsidianDark
        ) {
            Scaffold(
                containerColor = ObsidianDark,
                topBar = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Watch Together",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Live anime parties",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        // '+' Button requested by user to enter room code!
                        IconButton(
                            onClick = {
                                if (!viewModel.isLoggedIn) {
                                    showAuthSheet = true
                                    return@IconButton
                                }
                                inputCode = ""
                                joinError = null
                                showJoinCodeDialog = true
                            },
                            modifier = Modifier
                                .background(CinematicRed, CircleShape)
                                .size(40.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add Room Code", tint = Color.White)
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    if (viewModel.isLoadingW2GRooms) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CinematicRed)
                        }
                    } else if (viewModel.w2gPublicRooms.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.Groups,
                                contentDescription = null,
                                tint = TextSecondary.copy(alpha = 0.5f),
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No Public Rooms Streaming",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tap the + button above to join with a code, or create your own room from the watch page!",
                                fontSize = 13.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Text(
                                    text = "PUBLIC LIVE ROOMS (${viewModel.w2gPublicRooms.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary.copy(alpha = 0.8f),
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            items(viewModel.w2gPublicRooms, key = { it.public_id }) { room ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!viewModel.isLoggedIn) {
                                                showAuthSheet = true
                                                return@clickable
                                            }
                                            viewModel.joinW2GRoomByCode(
                                                code = room.public_id,
                                                onSuccess = { onDismiss() },
                                                onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() }
                                            )
                                        },
                                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val posterUrl = room.anime?.fullPosterUrl ?: ""
                                        AsyncImage(
                                            model = posterUrl,
                                            contentDescription = room.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 60.dp, height = 85.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = room.anime?.displayName ?: room.name ?: "Anime Room",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Spacer(modifier = Modifier.height(4.dp))

                                            Text(
                                                text = "Episode ${room.episode?.episodeNumber ?: 1} • Host: ${room.host?.name ?: "Host"}",
                                                fontSize = 12.sp,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Spacer(modifier = Modifier.height(8.dp))

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    color = CinematicRed.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "🔴 LIVE",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = CinematicRed,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Surface(
                                                    color = Color.White.copy(alpha = 0.1f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = (room.track ?: "SUB").uppercase(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextPrimary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Text(
                                                    text = "👥 ${room.members ?: 1}",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }

                                        Icon(
                                            Icons.Filled.ChevronRight,
                                            contentDescription = "Join",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showJoinCodeDialog) {
                        AlertDialog(
                            onDismissRequest = { showJoinCodeDialog = false },
                            containerColor = ObsidianCard,
                            title = {
                                Text(
                                    text = "Join Watch Party",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = "Enter your friend's 12-character room code:",
                                        color = TextSecondary,
                                        fontSize = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedTextField(
                                        value = inputCode,
                                        onValueChange = { inputCode = it },
                                        placeholder = { Text("e.g. xnqlrpw9x1aa", color = TextSecondary.copy(alpha = 0.5f)) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = CinematicRed,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (joinError != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(text = joinError!!, color = Color(0xFFEF4444), fontSize = 12.sp)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val code = inputCode.trim()
                                        if (code.isEmpty()) {
                                            joinError = "Please enter room code"
                                            return@Button
                                        }
                                        isJoining = true
                                        viewModel.joinW2GRoomByCode(
                                            code = code,
                                            onSuccess = {
                                                isJoining = false
                                                showJoinCodeDialog = false
                                                onDismiss()
                                            },
                                            onError = { err ->
                                                isJoining = false
                                                joinError = err
                                            }
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                                    enabled = !isJoining
                                ) {
                                    if (isJoining) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                                    } else {
                                        Text("Join", fontWeight = FontWeight.Bold)
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showJoinCodeDialog = false }) {
                                    Text("Cancel", color = TextSecondary)
                                }
                            }
                        )
                    }

                    if (showAuthSheet) {
                        Dialog(
                            onDismissRequest = { showAuthSheet = false },
                            properties = DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = ObsidianDark
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(16.dp)
                                ) {
                                    AuthSheet(
                                        viewModel = viewModel,
                                        onDismiss = { showAuthSheet = false }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


private fun cineflixProfileKey(uid: String?): String =
    MessageDigest.getInstance("SHA-256").digest((uid?.let { "account:" + it } ?: "guest").toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

private fun cineflixPhotoFile(context: android.content.Context, key: String): AtomicFile =
    AtomicFile(File(context.noBackupFilesDir, "profile_photo_$key.jpg"))

private fun saveCineflixPhoto(context: android.content.Context, uri: android.net.Uri, key: String) {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0)
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > 1024) sample *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: error("Invalid image")
    try {
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width-side)/2, (bitmap.height-side)/2, side, side)
        val scaled = if (side > 512) Bitmap.createScaledBitmap(square, 512, 512, true) else square
        try {
            val file = cineflixPhotoFile(context, key)
            val output = file.startWrite()
            try {
                check(scaled.compress(Bitmap.CompressFormat.JPEG, 90, output))
                file.finishWrite(output)
            } catch (e: Throwable) { file.failWrite(output); throw e }
        } finally {
            if (scaled !== square) scaled.recycle()
            if (square !== bitmap) square.recycle()
        }
    } finally { bitmap.recycle() }
}

@Composable
private fun CineflixProfileRow(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF252525)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFFAAAAAA), fontSize = 12.sp)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color(0xFF777777), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun CineflixProfileGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFAAAAAA), modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 7.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color(0xFF151515))
        .border(1.dp, Color(0xFF282828), RoundedCornerShape(17.dp)), content = content)
}

@Composable
fun SettingsScreen(
    viewModel: MovieViewModel,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToWatchlist: () -> Unit = {},
    onNavigateToManageCategories: () -> Unit = {},
    onNavigateToDownloads: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = rememberCineflixUser()
    val history by viewModel.historyList.collectAsState()
    val favorites by viewModel.favoritesList.collectAsState()
    val prefs = remember { context.getSharedPreferences("cineflix_profile", android.content.Context.MODE_PRIVATE) }
    var localName by remember { mutableStateOf(prefs.getString("name", "CineFlix User").orEmpty().ifBlank { "CineFlix User" }) }
    val name = account?.displayName?.takeIf { it.isNotBlank() } ?: account?.email?.substringBefore("@") ?: localName
    val key = remember(account?.uid) { cineflixProfileKey(account?.uid) }
    var photoVersion by remember(key) { mutableIntStateOf(0) }
    var localPhoto by remember(key) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(key, photoVersion) {
        localPhoto = withContext(Dispatchers.IO) {
            try { cineflixPhotoFile(context, key).openRead().use { BitmapFactory.decodeStream(it) } } catch (_: Exception) { null }
        }
    }
    var pendingPhotoKey by rememberSaveable { mutableStateOf<String?>(null) }
    var photoBusy by remember { mutableStateOf(false) }
    var showPhoto by remember { mutableStateOf(false) }
    var showName by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var showPremium by remember { mutableStateOf(false) }
    var showAccount by rememberSaveable { mutableStateOf(false) }
    var showTvDevices by rememberSaveable { mutableStateOf(false) }
    var showAppSettings by rememberSaveable { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    var pinCreated by remember { mutableStateOf(com.example.util.AdultPinStore(context).hasPin) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        val target = pendingPhotoKey
        pendingPhotoKey = null
        if (uri != null && target != null && target == key) {
            photoBusy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { saveCineflixPhoto(context, uri, target) }
                    photoVersion++
                    Toast.makeText(context, "Profile picture updated", Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { Toast.makeText(context, "Unable to open picture", Toast.LENGTH_SHORT).show() }
                finally { photoBusy = false }
            }
        }
    }
    if (showAccount) {
        CineflixAccountPage(firstRun = false, onClose = { showAccount = false })
        return
    }
    if (showTvDevices) {
        CineflixTvDevicesScreen(onBack = { showTvDevices = false }, onSignIn = { showTvDevices = false; showAccount = true })
        return
    }
    if (showAppSettings) {
        BackHandler { showAppSettings = false }
        CineflixAppSettings(viewModel, onNavigateToHistory, onNavigateToWatchlist, onNavigateToManageCategories, onNavigateToDownloads, onBack = { showAppSettings = false })
        return
    }
    if (showPin) AdultPinDialog(manage = true, onDismiss = { showPin = false }, onSuccess = {
        pinCreated = true
        viewModel.lockAdultCategory()
        showPin = false
    })
    if (showPhoto) AlertDialog(
        onDismissRequest = { showPhoto = false },
        containerColor = Color(0xFF191919),
        title = { Text("Profile picture", color = Color.White) },
        text = { Text("Customize your profile on this device.", color = Color(0xFFAAAAAA)) },
        confirmButton = { TextButton(onClick = {
            showPhoto = false
            pendingPhotoKey = key
            try { picker.launch("image/*") } catch (_: Exception) { pendingPhotoKey = null; Toast.makeText(context, "Image picker unavailable", Toast.LENGTH_SHORT).show() }
        }) { Text("Choose picture", color = Color.White) } },
        dismissButton = {
            if (localPhoto != null) TextButton(onClick = {
                showPhoto = false
                scope.launch { withContext(Dispatchers.IO) { cineflixPhotoFile(context, key).delete() }; photoVersion++ }
            }) { Text("Remove", color = Color(0xFFAAAAAA)) }
            else TextButton(onClick = { showPhoto = false }) { Text("Cancel", color = Color(0xFFAAAAAA)) }
        }
    )
    if (showName) AlertDialog(
        onDismissRequest = { showName = false },
        containerColor = Color(0xFF191919),
        title = { Text("Edit profile name", color = Color.White) },
        text = { OutlinedTextField(nameInput, { nameInput = it.take(80) }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { TextButton(enabled = nameInput.isNotBlank(), onClick = {
            localName = nameInput.trim()
            prefs.edit().putString("name", localName).apply()
            showName = false
        }) { Text("Save", color = Color.White) } },
        dismissButton = { TextButton(onClick = { showName = false }) { Text("Cancel", color = Color(0xFFAAAAAA)) } }
    )
    if (showPremium) AlertDialog(
        onDismissRequest = { showPremium = false },
        containerColor = Color(0xFF191919),
        title = { Text("CineFlix Premium", color = Color.White) },
        text = { Text("Premium is coming soon. Plans and purchases are not available yet. All current features remain free.", color = Color(0xFFCCCCCC)) },
        confirmButton = { TextButton(onClick = { showPremium = false }) { Text("Got it", color = Color.White) } }
    )
    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp)) {
        Text("Profile", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF242424), Color(0xFF111111))))
            .border(1.dp, Color(0xFF333333), RoundedCornerShape(22.dp)).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF303030)).border(1.dp, Color(0xFF555555), CircleShape), contentAlignment = Alignment.Center) {
                    if (localPhoto != null) AsyncImage(model = localPhoto, contentDescription = "Profile picture", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else if (account?.photoUrl != null) AsyncImage(model = account.photoUrl.toString(), contentDescription = "Profile picture", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Text(name.take(1).uppercase(), fontSize = 34.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(Color.White).clickable(enabled = !photoBusy) { showPhoto = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit picture", tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(name, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(account?.email ?: "Guest profile", fontSize = 13.sp, color = Color(0xFFAAAAAA), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { showAccount = true }, shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) {
                Text(if (account == null) "Sign in / Create account" else "Manage account")
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color(0xFF191919)).border(1.dp, Color(0xFF393939), RoundedCornerShape(17.dp))
            .clickable { showPremium = true }.padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(27.dp))
            Column(Modifier.weight(1f)) {
                Text("CineFlix Premium", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Coming soon", color = Color(0xFFAAAAAA), fontSize = 12.sp)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Color(0xFF888888))
        }
        Spacer(Modifier.height(14.dp))
        CineflixProfileGroup("Account") {
            CineflixProfileRow(Icons.Filled.Person, "Account & security", if (account == null) "Sign in with Google or email" else "Manage your verified account") { showAccount = true }
            if (account == null) {
                HorizontalDivider(color = Color(0xFF282828))
                CineflixProfileRow(Icons.Filled.Edit, "Edit profile name", "Saved on this device") { nameInput = localName; showName = true }
            }
            HorizontalDivider(color = Color(0xFF282828))
            CineflixProfileRow(Icons.Filled.Lock, "18+ Content PIN", if (account == null) "Sign in required" else if (pinCreated) "Manage your PIN" else "Set a 4-digit PIN") { if (account == null) showAccount = true else showPin = true }
            HorizontalDivider(color = Color(0xFF282828))
            CineflixProfileRow(Icons.Filled.Tv, "TV devices", "Link and manage your Android TV") { if (account == null) showAccount = true else showTvDevices = true }
        }
        Spacer(Modifier.height(12.dp))
        CineflixProfileGroup("Your library") {
            CineflixProfileRow(Icons.Filled.History, "Continue watching", "${history.distinctBy { it.subjectId }.size} in progress") { onNavigateToHistory() }
            HorizontalDivider(color = Color(0xFF282828))
            CineflixProfileRow(Icons.Filled.Favorite, "My List", "${favorites.size} saved titles") { onNavigateToWatchlist() }
            HorizontalDivider(color = Color(0xFF282828))
            CineflixProfileRow(Icons.Filled.Download, "Downloads", "Watch offline") { onNavigateToDownloads() }
        }
        Spacer(Modifier.height(12.dp))
        CineflixProfileGroup("Preferences") {
            CineflixProfileRow(Icons.Filled.Settings, "App Settings", "Playback, notifications, storage and updates") { showAppSettings = true }
            HorizontalDivider(color = Color(0xFF282828))
            CineflixProfileRow(Icons.Filled.List, "Manage Categories", "Customize your home feed") { onNavigateToManageCategories() }
            HorizontalDivider(color = Color(0xFF282828))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text("Usage statistics", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text("Anonymous installation and foreground activity timestamps are used for aggregate app counts. Account email and viewing history are not sent by this counter.", color = Color(0xFFAAAAAA), fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        CineflixProfileGroup("Community") {
            CineflixProfileRow(Icons.Filled.Send, "Official Telegram Channel", "@cineflixhg • Releases and updates") {
                try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/cineflixhg"))) }
                catch (_: Exception) { Toast.makeText(context, "No app available to open channel", Toast.LENGTH_SHORT).show() }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.cineflix_splash_mark), null, Modifier.size(23.dp))
            Text("CineFlix", color = Color(0xFFAAAAAA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(80.dp))
    }
}
