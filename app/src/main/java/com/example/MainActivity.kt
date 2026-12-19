package com.example

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.MediaType
import com.example.firebase.CloudMediaRepository
import com.example.firebase.configureAppCheck
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.signOutGoogle
import com.example.ui.AuraPlayApp
import com.example.ui.auth.AuthScreen
import com.example.ui.theme.AuraPlayTheme
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.GeminiAiViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.PlayerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val libraryViewModel: LibraryViewModel by viewModels()
    private val playerViewModel: PlayerViewModel by viewModels()
    private val networkToolsViewModel: com.example.ui.viewmodel.NetworkAndToolsViewModel by viewModels()

    private var isInPipModeState by mutableStateOf(false)
    private var isOnVideoScreen by mutableStateOf(false)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> playerViewModel.togglePlayPause()
                ACTION_PIP_NEXT -> playerViewModel.skipNext()
                ACTION_PIP_PREV -> playerViewModel.skipPrevious()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
            addAction(ACTION_PIP_PREV)
        }
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Keep PiP RemoteActions & aspect ratio synced with live playback state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    playerViewModel.uiState.collect { state ->
                        if (isOnVideoScreen || isInPipModeState) {
                            runCatching {
                                setPictureInPictureParams(buildPipParams(state.isPlaying, state.videoWidth, state.videoHeight))
                            }
                        }
                    }
                }
            }
        }

        setContent {
            val themeStyle by libraryViewModel.themeStyle.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(themeStyle.isLight) {
                val barStyle = if (themeStyle.isLight) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            val useLocalMode by libraryViewModel.useLocalMode.collectAsStateWithLifecycle()
            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            var isGoogleSigningIn by remember { mutableStateOf(false) }
            var googleSignInError by remember { mutableStateOf<String?>(null) }

            DisposableEffect(Unit) {
                val authListener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(authListener)
                onDispose { Firebase.auth.removeAuthStateListener(authListener) }
            }

            val authScope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(this) }

            AuraPlayTheme(themeStyle = themeStyle) {
                val signedInUser = currentUser
                when {
                    signedInUser != null -> {
                        val uid = signedInUser.uid
                        key(uid) {
                            val cloudSyncViewModel: CloudSyncViewModel = viewModel(
                                key = "cloud_$uid",
                                factory = viewModelFactory {
                                    initializer {
                                        CloudSyncViewModel(
                                            repository = CloudMediaRepository(applicationContext),
                                            currentUserId = uid
                                        )
                                    }
                                }
                            )
                            val geminiAiViewModel: GeminiAiViewModel = viewModel(
                                key = "ai_$uid",
                                factory = viewModelFactory {
                                    initializer { GeminiAiViewModel() }
                                }
                            )
                            AuraPlayApp(
                                libraryViewModel = libraryViewModel,
                                playerViewModel = playerViewModel,
                                networkToolsViewModel = networkToolsViewModel,
                                cloudSyncViewModel = cloudSyncViewModel,
                                geminiAiViewModel = geminiAiViewModel,
                                isCloudSignedIn = true,
                                isGoogleSigningIn = false,
                                googleSignInError = null,
                                userDisplayName = signedInUser.displayName.orEmpty(),
                                userEmail = signedInUser.email.orEmpty(),
                                onRequestGoogleSignIn = {},
                                onSwitchToLocalMode = {
                                    signOutGoogle(
                                        credentialManager = credentialManager,
                                        scope = authScope,
                                        onSignOutComplete = {
                                            libraryViewModel.setUseLocalMode(true)
                                            currentUser = null
                                        }
                                    )
                                },
                                onSignOut = {
                                    signOutGoogle(
                                        credentialManager = credentialManager,
                                        scope = authScope,
                                        onSignOutComplete = {
                                            libraryViewModel.setUseLocalMode(false)
                                            currentUser = null
                                        }
                                    )
                                },
                                isInPipMode = isInPipModeState,
                                onRequestEnterPip = { enterVideoPip() },
                                onVideoScreenStateChanged = { onVideo -> isOnVideoScreen = onVideo }
                            )
                        }
                    }

                    useLocalMode -> {
                        // Local Mode: ZERO Firestore instantiation or listeners; Gemini AI uses App Check (no sign-in required)
                        key("local_mode") {
                            val geminiAiViewModel: GeminiAiViewModel = viewModel(
                                key = "ai_local_mode",
                                factory = viewModelFactory {
                                    initializer { GeminiAiViewModel() }
                                }
                            )
                            AuraPlayApp(
                                libraryViewModel = libraryViewModel,
                                playerViewModel = playerViewModel,
                                networkToolsViewModel = networkToolsViewModel,
                                cloudSyncViewModel = null,
                                geminiAiViewModel = geminiAiViewModel,
                                isCloudSignedIn = false,
                                isGoogleSigningIn = isGoogleSigningIn,
                                googleSignInError = googleSignInError,
                                userDisplayName = "",
                                userEmail = "",
                                onRequestGoogleSignIn = {
                                    if (!isGoogleSigningIn) {
                                        googleSignInError = null
                                        isGoogleSigningIn = true
                                        onGoogleSignInClicked(
                                            context = this@MainActivity,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                isGoogleSigningIn = false
                                                googleSignInError = null
                                                libraryViewModel.setUseLocalMode(false)
                                                currentUser = Firebase.auth.currentUser
                                            },
                                            onAuthError = { msg ->
                                                isGoogleSigningIn = false
                                                googleSignInError = msg
                                            },
                                            scope = authScope,
                                            onAuthCancelled = {
                                                isGoogleSigningIn = false
                                            }
                                        )
                                    }
                                },
                                onSwitchToLocalMode = {},
                                onSignOut = {
                                    googleSignInError = null
                                    libraryViewModel.setUseLocalMode(false)
                                },
                                isInPipMode = isInPipModeState,
                                onRequestEnterPip = { enterVideoPip() },
                                onVideoScreenStateChanged = { onVideo -> isOnVideoScreen = onVideo }
                            )
                        }
                    }

                    else -> {
                        AuthScreen(
                            onAuthSuccess = {
                                libraryViewModel.setUseLocalMode(false)
                                currentUser = Firebase.auth.currentUser
                            },
                            onContinueLocalMode = {
                                libraryViewModel.setUseLocalMode(true)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = playerViewModel.uiState.value
        if (isOnVideoScreen && state.isPlaying && state.currentMedia?.mediaType == MediaType.VIDEO) {
            enterVideoPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val state = playerViewModel.uiState.value
        runCatching {
            val params = buildPipParams(state.isPlaying, state.videoWidth, state.videoHeight)
            enterPictureInPictureMode(params)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(isPlaying: Boolean, width: Int, height: Int): PictureInPictureParams {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val rawRatio = safeW.toFloat() / safeH.toFloat()
        // Android PiP requires aspect ratio between 1:2.39 and 2.39:1
        val ratio = when {
            rawRatio > 2.35f -> Rational(235, 100)
            rawRatio < 0.43f -> Rational(43, 100)
            else -> Rational(safeW, safeH)
        }

        val prevAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_previous),
            "上一曲",
            "上一曲",
            PendingIntent.getBroadcast(
                this,
                101,
                Intent(ACTION_PIP_PREV).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlaying) "暂停" else "播放",
            if (isPlaying) "暂停" else "播放",
            PendingIntent.getBroadcast(
                this,
                102,
                Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        val nextAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_next),
            "下一曲",
            "下一曲",
            PendingIntent.getBroadcast(
                this,
                103,
                Intent(ACTION_PIP_NEXT).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(prevAction, playPauseAction, nextAction))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isOnVideoScreen && isPlaying)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PIP_PLAY_PAUSE = "com.example.action.PIP_PLAY_PAUSE"
        private const val ACTION_PIP_NEXT = "com.example.action.PIP_NEXT"
        private const val ACTION_PIP_PREV = "com.example.action.PIP_PREV"
    }
}
