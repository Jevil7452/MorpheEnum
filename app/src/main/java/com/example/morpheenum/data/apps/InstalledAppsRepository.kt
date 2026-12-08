package com.example.morpheenum.data.apps

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
)

/** Lists installed packages. Needs QUERY_ALL_PACKAGES to see everything on Android 11+. */
class InstalledAppsRepository(private val packageManager: PackageManager) {

    suspend fun load(includeSystem: Boolean): List<InstalledApp> = withContext(Dispatchers.IO) {
        packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            .asSequence()
            .map { info ->
                InstalledApp(
                    packageName = info.packageName,
                    label = info.loadLabel(packageManager).toString(),
                    // Updated system apps still carry FLAG_SYSTEM, so they count as system apps.
                    isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                )
            }
            .filter { includeSystem || !it.isSystem }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
