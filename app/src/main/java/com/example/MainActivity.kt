package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ShubhyogRepository
import com.example.data.authStateFlow
import com.example.ui.ShubhyogViewModel
import com.example.ui.screens.AppRoot
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.ShubhyogHRTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShubhyogHRTheme {
                ShubhyogAppEntry()
            }
        }
    }
}

@Composable
private fun ShubhyogAppEntry() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        key(user.uid) {
            val viewModel: ShubhyogViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val repository = ShubhyogRepository(app.applicationContext)
                        ShubhyogViewModel(
                            repository = repository,
                            currentUserId = user.uid,
                            firebaseUser = user
                        )
                    }
                }
            )
            AppRoot(viewModel = viewModel)
        }
    }
}
