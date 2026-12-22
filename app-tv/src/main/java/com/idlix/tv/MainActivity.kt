package com.idlix.tv

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.idlix.data.update.AppUpdateManager
import com.idlix.tv.ui.navigation.AppNavigation
import com.idlix.tv.ui.theme.IdlixTvTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingDeepLink = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.idlix.data.local.PlayerAppearanceStore.init(this)
        // Keep screen on while TV app is running
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pendingDeepLink.value = intent?.data

        setContent {
            val deepLinkUri by pendingDeepLink.collectAsState()
            IdlixTvTheme {
                AppNavigation(
                    pendingDeepLinkUri = deepLinkUri,
                    onDeepLinkConsumed = { pendingDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { uri ->
            pendingDeepLink.value = uri
        }
    }

    override fun onResume() {
        super.onResume()
        AppUpdateManager.resumePendingInstallIfAllowed(this)
    }
}
