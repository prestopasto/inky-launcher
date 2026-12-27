package com.inkylauncher.data

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val userHandle: UserHandle,
    val sortKey: String,
    val bucketKey: String,
    val isSystemApp: Boolean = false
) {
    val componentKey: String get() = "$packageName/$activityName"
}

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private var ignoreLeadingThe: Boolean = true
    private var registered = false

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
    }

    fun start(ignoreLeadingThe: Boolean = true) {
        this.ignoreLeadingThe = ignoreLeadingThe
        if (!registered) {
            launcherApps.registerCallback(callback)
            registered = true
        }
        refresh()
    }

    fun stop() {
        if (registered) {
            launcherApps.unregisterCallback(callback)
            registered = false
        }
    }

    fun setIgnoreLeadingThe(ignore: Boolean) {
        if (ignoreLeadingThe != ignore) {
            ignoreLeadingThe = ignore
            refresh()
        }
    }

    fun refresh() {
        val ownPackage = context.packageName
        val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(Process.myUserHandle()))
        val entries = buildList {
            for (profile in profiles) {
                val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
                for (info in activities) {
                    val pkg = info.applicationInfo.packageName
                    // Exclude the main launcher activity itself, but keep standalone Quick Note discoverable if desired
                    if (pkg == ownPackage && info.name.endsWith("MainActivity")) continue
                    val label = info.label?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                    val isSystemApp = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    add(
                        AppEntry(
                            packageName = pkg,
                            activityName = info.name,
                            label = label,
                            userHandle = profile,
                            sortKey = AppIndex.normalizedSortKey(label, ignoreLeadingThe),
                            bucketKey = AppIndex.bucketForLabel(label, ignoreLeadingThe),
                            isSystemApp = isSystemApp
                        )
                    )
                }
            }
        }.sortedWith(compareBy<AppEntry> { it.bucketKey == "#" }.thenBy { it.sortKey }.thenBy { it.label })

        _apps.value = entries
    }

    fun launch(entry: AppEntry): Boolean {
        return runCatching {
            launcherApps.startMainActivity(
                ComponentName(entry.packageName, entry.activityName),
                entry.userHandle,
                null,
                null
            )
            true
        }.getOrElse { false }
    }

    fun openAppInfo(entry: AppEntry): Boolean {
        return runCatching {
            launcherApps.startAppDetailsActivity(
                ComponentName(entry.packageName, entry.activityName),
                entry.userHandle,
                null,
                null
            )
            true
        }.getOrElse { false }
    }

    fun createUninstallIntent(entry: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", entry.packageName, null)).apply {
            putExtra(Intent.EXTRA_USER, entry.userHandle)
        }

    fun canUninstall(entry: AppEntry): Boolean {
        val disallowAppsControl = runCatching {
            userManager.hasUserRestriction(UserManager.DISALLOW_APPS_CONTROL)
        }.getOrDefault(false)
        val disallowUninstall = runCatching {
            userManager.hasUserRestriction(UserManager.DISALLOW_UNINSTALL_APPS)
        }.getOrDefault(false)
        val hasHandler = runCatching {
            context.packageManager.resolveActivity(
                createUninstallIntent(entry),
                PackageManager.MATCH_DEFAULT_ONLY
            ) != null
        }.getOrDefault(false)
        return AppIndex.isUninstallAllowed(
            packageName = entry.packageName,
            ownPackageName = context.packageName,
            isSystemApp = entry.isSystemApp,
            disallowAppsControl = disallowAppsControl,
            disallowUninstallApps = disallowUninstall,
            hasUninstallHandler = hasHandler
        )
    }

    fun isDefaultHomeLauncher(): Boolean {
        val roleHeld = runCatching {
            val roleManager = context.getSystemService(RoleManager::class.java)
            roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        }.getOrDefault(false)
        if (roleHeld) return true
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun resolveCurrentHomePackage(): String {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName ?: "none"
    }

    companion object {
        val KNOWN_READING_PACKAGES = setOf(
            "com.amazon.kindle",
            "org.koreader.launcher",
            "com.overdrive.mobile.android.libby",
            "com.kobobooks.android",
            "com.flyersoft.moonreader",
            "com.flyersoft.moonreaderp",
            "com.readwise.reader",
            "com.instapaper.android",
            "com.onyx.kreader"
        )
    }
}
