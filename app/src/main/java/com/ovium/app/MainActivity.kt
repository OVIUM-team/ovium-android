package com.ovium.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.ovium.app.data.remote.ApiClient
import com.ovium.app.data.sync.SincronizacionPesajesWorker
import com.ovium.app.ui.navigation.OviumNavHost
import com.ovium.app.ui.theme.OviumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApiClient.inicializar(applicationContext)
        SincronizacionPesajesWorker.programar(applicationContext)
        enableEdgeToEdge()
        setContent {
            OviumTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        OviumNavHost()
                    }
                }
            }
        }
    }
}
