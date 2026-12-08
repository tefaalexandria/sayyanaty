package com.sayyanaty.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.sayyanaty.app.notify.Reminders
import com.sayyanaty.app.ui.AppRoot
import com.sayyanaty.app.ui.AppViewModel
import com.sayyanaty.app.ui.SayyanatyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // التنبيهات مش مستعجلة على أول فريم: بنجهّزها في الخلفية بدل ما تعطّل الستارت.
        // مش بنعيد الجدولة من الأول كل مرة التطبيق يفتح، عشان ميعاد التذكير ميتأجلش للأبد.
        lifecycleScope.launch(Dispatchers.IO) {
            Reminders.ensureChannel(this@MainActivity)
            Reminders.schedule(this@MainActivity)
            Reminders.restoreOdometer(this@MainActivity)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        setContent {
            val vm: AppViewModel = viewModel()
            if (intent?.getBooleanExtra("odometer", false) == true) {
                vm.requestOdometer(intent?.getLongExtra("carId", 0L) ?: 0L)
            }
            SayyanatyTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppRoot(vm)
                    }
                }
            }
        }
    }
}
