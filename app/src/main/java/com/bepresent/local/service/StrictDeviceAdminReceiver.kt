package com.bepresent.local.service

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

class StrictDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(context, "Strict Mode Uninstall Guard enabled", Toast.LENGTH_SHORT).show()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Disabling Strict Mode Guard allows BePresent Local to be uninstalled during active focus sessions."
    }

    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, StrictDeviceAdminReceiver::class.java)
    }
}
