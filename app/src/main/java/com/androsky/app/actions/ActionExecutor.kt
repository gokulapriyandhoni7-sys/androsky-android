package com.androsky.app.actions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.androsky.app.ai.AndroskyPlan
import com.androsky.app.services.AndroskyAccessibilityService
import java.net.URLEncoder

class ActionExecutor(private val ctx: Context) {

    fun execute(plan: AndroskyPlan): String {
        return when (plan.action) {
            "call" -> placeCall(plan.target)
            "whatsapp" -> openWhatsApp(plan.target, plan.message.ifBlank { "hi" })
            "youtube_search" -> searchYouTube(plan.target)
            "open_app" -> launchApp(plan.target)
            "settings" -> openSystemSettings(plan.target)
            "web_search" -> runWebSearch(plan.target)
            "back" -> runNav("Back") { it.performBack() }
            "home" -> runNav("Home") { it.performHome() }
            "recents" -> runNav("Recents") { it.performRecents() }
            "scroll_down" -> runNav("Scroll") { it.performScrollDown() }
            "tap_text" -> {
                val svc = AndroskyAccessibilityService.instance
                    ?: return "Please enable Androsky Accessibility Service first."
                if (svc.clickNodeByTextOrDesc(plan.target)) "Tapped ${plan.target}" else "Label not found: ${plan.target}"
            }
            else -> plan.reply.ifBlank { "Done." }
        }
    }

    private fun runNav(label: String, op: (AndroskyAccessibilityService) -> Boolean): String {
        val svc = AndroskyAccessibilityService.instance
            ?: return "Enable Androsky Accessibility Service for $label."
        return if (op(svc)) "$label completed." else "$label failed."
    }

    private fun placeCall(target: String): String {
        val digitsOnly = target.filter { it.isDigit() }
        val phone = if (digitsOnly.length >= 7) {
            target.filter { it.isDigit() || it == '+' }
        } else {
            findContactPhone(target)
        }
        if (phone.isNullOrBlank()) {
            return "Contact \"$target\" not found or READ_CONTACTS permission missing."
        }
        val canCall = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val callIntent = Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$phone")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        ctx.startActivity(callIntent)
        return if (canCall) "Calling $target ($phone)" else "Dialing $target ($phone)"
    }

    private fun findContactPhone(queryName: String): String? {
        val allowed = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!allowed) return null
        val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val where = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            cols,
            where,
            arrayOf("%$queryName%"),
            null
        )?.use { c ->
            if (c.moveToFirst()) return c.getString(0)?.filter { it.isDigit() || it == '+' }
        }
        return null
    }

    private fun openWhatsApp(rawPhone: String, text: String): String {
        var digits = rawPhone.filter { it.isDigit() }
        if (digits.length == 10) digits = "91$digits"
        val msg = URLEncoder.encode(text, "UTF-8")
        val deepLink = if (digits.isNotBlank()) {
            "https://api.whatsapp.com/send?phone=$digits&text=$msg"
        } else {
            "https://api.whatsapp.com/send?text=$msg"
        }
        AndroskyAccessibilityService.armWhatsAppAutoSend()
        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            setPackage("com.whatsapp")
        }
        return try {
            ctx.startActivity(waIntent)
            "WhatsApp opened — auto-sending \"$text\" to +$digits"
        } catch (_: Exception) {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            "WhatsApp link opened for +$digits"
        }
    }

    private fun searchYouTube(q: String): String {
        val yt = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", q)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return try {
            ctx.startActivity(yt)
            "Searching YouTube for $q"
        } catch (_: Exception) {
            val web = "https://www.youtube.com/results?search_query=${URLEncoder.encode(q, "UTF-8")}"
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            "Opened YouTube search for $q"
        }
    }

    private fun launchApp(appName: String): String {
        val target = appName.lowercase()
        val pm = ctx.packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val hit = list.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(target) }
            ?: return "App not found: $appName"
        val launch = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
            ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
            ?: return "Cannot launch $appName"
        ctx.startActivity(launch)
        return "Launched ${hit.loadLabel(pm)}"
    }

    private fun openSystemSettings(query: String): String {
        val act = when {
            query.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
            query.contains("wifi") || query.contains("wi-fi") -> Settings.ACTION_WIFI_SETTINGS
            query.contains("brightness") || query.contains("display") -> Settings.ACTION_DISPLAY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        ctx.startActivity(Intent(act).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
        return "Opened system settings."
    }

    private fun runWebSearch(q: String): String {
        val url = "https://www.google.com/search?q=${URLEncoder.encode(q, "UTF-8")}"
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        return "Searching web for $q"
    }
}
