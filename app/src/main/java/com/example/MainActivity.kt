package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppThemeMode
import com.example.data.UserPreferences
import com.example.data.UserPreferencesStore
import com.example.ui.navigation.CrewBookApp
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.CrewBookTheme
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before any UI or Firebase operations.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current.applicationContext
            val prefsStore = remember(context) { UserPreferencesStore(context) }
            val userPrefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (userPrefs.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            CrewBookTheme(darkTheme = darkTheme) {
                CrewBookRoot(prefsStore = prefsStore, userPrefs = userPrefs)
            }
        }
    }
}

@Composable
private fun CrewBookRoot(
    prefsStore: UserPreferencesStore,
    userPrefs: UserPreferences
) {
    val scope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            CrewBookApp(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
                userPrefs = userPrefs,
                onThemeModeChange = { mode -> scope.launch { prefsStore.setThemeMode(mode) } },
                onSheetsTableModeChange = { enabled -> scope.launch { prefsStore.setSheetsTableMode(enabled) } },
                onSlipsTableModeChange = { enabled -> scope.launch { prefsStore.setSlipsTableMode(enabled) } }
            )
        }
    }
}
