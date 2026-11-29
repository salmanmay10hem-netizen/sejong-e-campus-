package kr.ecampus.agent.data.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Direct bridge to the user's installed Google Gemini app (Google AI Pro),
 * Gemini Web (gemini.google.com), and Google AI Studio API key portal.
 */
object GeminiAppBridge {
    private const val GEMINI_PKG = "com.google.android.apps.bard"
    private const val GOOGLE_PKG = "com.google.android.googlequicksearchbox"

    fun isGeminiAppInstalled(ctx: Context): Boolean =
        isPackageInstalled(ctx, GEMINI_PKG)

    private fun isPackageInstalled(ctx: Context, pkg: String): Boolean =
        runCatching {
            ctx.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            true
        }.getOrElse {
            @Suppress("DEPRECATION")
            runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
        }

    fun copyToClipboard(ctx: Context, label: String, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readClipboard(ctx: Context): String {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return ""
        val clip = cm.primaryClip ?: return ""
        if (clip.itemCount <= 0) return ""
        return clip.getItemAt(0).coerceToText(ctx)?.toString().orEmpty().trim()
    }

    /**
     * Copies prompt to clipboard and sends directly to the installed Gemini app (no chooser hunting),
     * falling back cleanly to Android share sheet or gemini.google.com if not installed.
     */
    fun launchGeminiWithPrompt(ctx: Context, prompt: String, imageUri: Uri? = null): String {
        copyToClipboard(ctx, "Sejong Pulse Prompt", prompt)

        if (isGeminiAppInstalled(ctx)) {
            val direct = Intent(Intent.ACTION_SEND).apply {
                setPackage(GEMINI_PKG)
                if (imageUri != null) {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, imageUri)
                    putExtra(Intent.EXTRA_TEXT, prompt)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, prompt)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { ctx.startActivity(direct); true }.getOrDefault(false)) {
                return "Sent straight to your Gemini app (also copied to clipboard)."
            }
            // Fallback: open Gemini app main launcher directly with prompt on clipboard
            val launch = ctx.packageManager.getLaunchIntentForPackage(GEMINI_PKG)
            if (launch != null && runCatching {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(launch)
                    true
                }.getOrDefault(false)
            ) {
                return "Opened Gemini app — prompt copied to clipboard, just paste & send!"
            }
        }

        // Fallback: Android share sheet
        val chooser = Intent(Intent.ACTION_SEND).apply {
            type = if (imageUri != null) "image/*" else "text/plain"
            if (imageUri != null) {
                putExtra(Intent.EXTRA_STREAM, imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            putExtra(Intent.EXTRA_TEXT, prompt)
            putExtra(Intent.EXTRA_TITLE, "Send Sejong Pulse context to Gemini")
        }
        runCatching {
            ctx.startActivity(
                Intent.createChooser(chooser, "Send to Gemini").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        return "Prompt copied — choose Gemini in the share sheet."
    }

    fun openAiStudioKeyPage(ctx: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }
    }

    fun openGeminiWebExternal(ctx: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://gemini.google.com/app")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }
    }
}
