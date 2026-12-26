package com.example

import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.example.data.AppDatabase
import com.example.data.AssetRepository
import com.example.data.AppDatabase.Companion.MIGRATION_1_2
import com.example.data.AppDatabase.Companion.MIGRATION_2_3
import com.example.ui.components.AssetGeneratorApp
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.MainViewModelFactory

class MainActivity : ComponentActivity() {
    private val database by lazy {
        Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "asset_generator.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }

    private val repository by lazy {
        AssetRepository(database.assetDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // google-services.json is supplied by the developer and is never committed.
        val firebaseApp = FirebaseApp.initializeApp(this)
        if (firebaseApp != null) {
            AppCheckInstaller.install()
            // Anonymous identity enables per-user task ownership and quota enforcement.
            // Replace/upgrade this flow with a permanent sign-in provider before public launch.
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser == null) auth.signInAnonymously()
        }

        val viewModel = ViewModelProvider(
            this,
            MainViewModelFactory(repository)
        )[MainViewModel::class.java]

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                AssetGeneratorApp(
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
