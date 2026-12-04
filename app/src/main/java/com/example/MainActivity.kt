package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.data.ThemePreferences
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.notifications.NotificationHelper
import com.example.ui.MainAppScaffold
import com.example.ui.auth.AuthScreen
import com.example.ui.theme.ConnectNowTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch(Dispatchers.Default) {
            NotificationHelper.ensureChannels(applicationContext)
        }
        setContent {
            ConnectNowAppRoot()
        }
    }
}

@Composable
fun ConnectNowAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
    val persistedTheme by themePrefs.themePreference.collectAsStateWithLifecycle(initialValue = "system")
    var themePreference by remember { mutableStateOf("system") }

    LaunchedEffect(persistedTheme) {
        themePreference = persistedTheme
    }

    val firebaseAuth = remember { Firebase.auth }
    val currentUser by firebaseAuth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = firebaseAuth.currentUser)

    LaunchedEffect(Unit) {
        if (firebaseAuth.currentUser == null) {
            // Allow the initial window surface transaction (wmsSync-VRI) to complete before Play Services IPC.
            withFrameNanos { }
            delay(400L)
            if (firebaseAuth.currentUser == null) {
                val credentialManager = CredentialManager.create(context)
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { },
                    onUnauthenticated = { },
                    scope = scope
                )
            }
        }
    }

    ConnectNowTheme(themePreference = themePreference) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val user = currentUser
            if (user == null) {
                AuthScreen(onAuthSuccess = { })
            } else {
                key(user.uid) {
                    MainAppScaffold(
                        currentUserId = user.uid,
                        onThemePreferenceChanged = { next -> themePreference = next }
                    )
                }
            }
        }
    }
}
