package com.example.uploader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        Log.d(LOG_TAG, "Received $action broadcast")

        val prefs = context.getSharedPreferences(PickFolderActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val hasTree = prefs.contains(PickFolderActivity.KEY_TREE_URI)
        if (!hasTree) {
            Log.d(LOG_TAG, "No persisted treeUri; nothing to schedule")
            return
        }

        WorkScheduler.scheduleDirectoryScan(context)
        Log.d(LOG_TAG, "Re-scheduled periodic work after boot")
    }

    companion object {
        private const val LOG_TAG = "BootReceiver"
    }
}
