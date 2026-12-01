package com.example.browser

import android.content.Context
import android.webkit.WebSettings
import com.example.data.models.UserAgentMode
import com.example.data.models.UserAgentProfileEntity

object UserAgentManager {

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val ANDROID_CHROME_MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun defaultAndroidUserAgent(context: Context): String {
        return runCatching { WebSettings.getDefaultUserAgent(context) }
            .getOrDefault(ANDROID_CHROME_MOBILE_UA)
    }

    fun resolveUserAgent(
        context: Context,
        mode: UserAgentMode,
        customUserAgent: String,
        perTabDesktopOverride: Boolean? = null
    ): String {
        if (perTabDesktopOverride == true) return DESKTOP_USER_AGENT
        if (perTabDesktopOverride == false && mode == UserAgentMode.DESKTOP_BROWSER) {
            return defaultAndroidUserAgent(context)
        }
        return when (mode) {
            UserAgentMode.ANDROID_MOBILE -> defaultAndroidUserAgent(context)
            UserAgentMode.DESKTOP_BROWSER -> DESKTOP_USER_AGENT
            UserAgentMode.CUSTOM -> customUserAgent.trim().ifEmpty { defaultAndroidUserAgent(context) }
        }
    }

    fun builtInProfiles(context: Context): List<UserAgentProfileEntity> = listOf(
        UserAgentProfileEntity(
            name = "Android Mobile (Default)",
            userAgent = defaultAndroidUserAgent(context),
            isDesktop = false,
            isBuiltIn = true
        ),
        UserAgentProfileEntity(
            name = "Desktop Browser (Linux Chrome)",
            userAgent = DESKTOP_USER_AGENT,
            isDesktop = true,
            isBuiltIn = true
        ),
        UserAgentProfileEntity(
            name = "Desktop Browser (Windows Chrome)",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            isDesktop = true,
            isBuiltIn = true
        )
    )
}
