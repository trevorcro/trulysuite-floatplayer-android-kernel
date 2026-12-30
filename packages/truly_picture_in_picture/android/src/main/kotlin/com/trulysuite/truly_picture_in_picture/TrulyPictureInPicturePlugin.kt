package com.trulysuite.truly_picture_in_picture

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.util.Rational
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * The app in Android's floating window (2026-12-29, for Float Player).
 * Channel "trulysuite/picture_in_picture": "isSupported", "enter" (width,
 * height: the window's shape) and "isFloating", each answering a Boolean.
 */
class TrulyPictureInPicturePlugin : FlutterPlugin, ActivityAware, MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null
    private var activity: Activity? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel = MethodChannel(binding.binaryMessenger, "trulysuite/picture_in_picture").also {
            it.setMethodCallHandler(this)
        }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel?.setMethodCallHandler(null)
        channel = null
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
                enter(call.argument<Int>("width") ?: 16, call.argument<Int>("height") ?: 9)
            )
            else -> result.notImplemented()
        }
    }

    private fun supported(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true

    private fun enter(width: Int, height: Int): Boolean {
        val shown = activity ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !supported()) return false
        // Android takes shapes from 1:2.39 to 2.39:1.
        val ratio = (width.coerceAtLeast(1).toDouble() / height.coerceAtLeast(1)).coerceIn(1 / 2.38, 2.38)
        return try {
            shown.enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                    .build()
            )
        } catch (e: Exception) {
            // Not declared by the activity, or not allowed just now.
            Log.w("TrulyPip", "enter: $e")
            false
        }
    }
}
