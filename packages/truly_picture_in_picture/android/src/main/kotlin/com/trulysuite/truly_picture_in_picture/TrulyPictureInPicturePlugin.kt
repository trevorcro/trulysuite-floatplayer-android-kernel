package com.trulysuite.truly_picture_in_picture

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import android.util.Rational
import android.widget.Toast
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * The app in Android's floating window (2026-12-29, for Surf and Float Browser).
 * Channel "trulysuite/picture_in_picture": "isSupported", "enter" (width,
 * height: the window's shape; buttons: the names of up to three on it), "say"
 * (a word of Android's own, which shows over any app) and "isFloating", each
 * answering a Boolean. It calls "button" with its name when one is tapped.
 */
class TrulyPictureInPicturePlugin : FlutterPlugin, ActivityAware, MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null
    private var activity: Activity? = null
    private var context: Context? = null

    /** Hears the window's buttons, from the first time it has any. */
    private var buttons: BroadcastReceiver? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        context = binding.applicationContext
        channel = MethodChannel(binding.binaryMessenger, "trulysuite/picture_in_picture").also {
            it.setMethodCallHandler(this)
        }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel?.setMethodCallHandler(null)
        channel = null
        buttons?.let { context?.unregisterReceiver(it) }
        buttons = null
        context = null
    }

    override fun onAttachedToActivity(binding: ActivityPluginBinding) {
        activity = binding.activity
    }

    override fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding) {
        activity = binding.activity
    }

    override fun onDetachedFromActivityForConfigChanges() {
        activity = null
    }

    override fun onDetachedFromActivity() {
        activity = null
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "isSupported" -> result.success(supported())
            "isFloating" -> result.success(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true
            )
            "enter" -> result.success(
                enter(
                    call.argument<Int>("width") ?: 16,
                    call.argument<Int>("height") ?: 9,
                    call.argument<List<String>>("buttons") ?: emptyList()
                )
            )
            "say" -> {
                context?.let { Toast.makeText(it, call.arguments as? String ?: "", Toast.LENGTH_SHORT).show() }
                result.success(true)
            }
            else -> result.notImplemented()
        }
    }

    private fun supported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true

    private fun enter(width: Int, height: Int, names: List<String>): Boolean {
        val shown = activity ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supported()) return false
        // Android takes shapes from 1:2.39 to 2.39:1.
        val ratio = (width.coerceAtLeast(1).toDouble() / height.coerceAtLeast(1)).coerceIn(1 / 2.38, 2.38)
        return try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                // None too: the last window's stay otherwise.
                .setActions(buttonsOf(shown, names))
            // Words drawn again at each size, not stretched as a video is.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.setSeamlessResizeEnabled("pageDown" !in names)
            shown.enterPictureInPictureMode(params.build())
        } catch (e: Exception) {
            // Not declared by the activity, or not allowed just now.
            Log.w("TrulyPip", "enter: $e")
            false
        }
    }

    private fun buttonsOf(shown: Activity, names: List<String>): List<RemoteAction> {
        if (names.isNotEmpty()) listen(shown.applicationContext)
        return names.mapIndexedNotNull { at, name ->
            when (name) {
                "pageUp" -> button(shown, at, name, R.drawable.truly_pip_page_up, "Page up")
                "pageDown" -> button(shown, at, name, R.drawable.truly_pip_page_down, "Page down")
                "previous" -> button(shown, at, name, R.drawable.truly_pip_previous, "Previous video")
                "add" -> button(shown, at, name, R.drawable.truly_pip_add, "Add to playlist")
                "next" -> button(shown, at, name, R.drawable.truly_pip_next, "Next video")
                else -> null
            }
        }
    }

    private fun button(shown: Activity, at: Int, name: String, icon: Int, label: String): RemoteAction {
        val tap = Intent(action(shown)).setPackage(shown.packageName).putExtra(NAME, name)
        return RemoteAction(
            Icon.createWithResource(shown, icon), label, label,
            PendingIntent.getBroadcast(
                shown, at, tap,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
    }

    private fun listen(app: Context) {
        if (buttons != null) return
        val hears = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                channel?.invokeMethod("button", intent.getStringExtra(NAME))
            }
        }
        val filter = IntentFilter(action(app))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(hears, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(hears, filter)
        }
        buttons = hears
    }

    private fun action(context: Context) = "${context.packageName}.TRULY_PIP_BUTTON"

    private companion object {
        const val NAME = "name"
    }
}
