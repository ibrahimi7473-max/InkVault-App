package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.di.InkVaultContainer
import com.inkvault.personal.core.backup.InkVaultBackupRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class InkVaultApplication : Application() {
  lateinit var container: InkVaultContainer
    private set

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var startedActivityCount = 0
  private var isChangingConfig = false

  override fun onCreate() {
    super.onCreate()
    container = InkVaultContainer(this)
    InkVaultBackupRuntime.provider = { container }
    appScope.launch { container.performStartupVaultMaintenance() }

    registerActivityLifecycleCallbacks(
      object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityStarted(activity: Activity) {
          val wasChanging = isChangingConfig
          isChangingConfig = false
          if (++startedActivityCount == 1 && !wasChanging) {
            container.securityVault.onAppForegrounded()
          }
        }

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) {
          isChangingConfig = activity.isChangingConfigurations
          if (--startedActivityCount <= 0) {
            startedActivityCount = 0
            if (!isChangingConfig) {
              container.securityVault.onAppBackgrounded()
            }
          }
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
      }
    )
  }
}
