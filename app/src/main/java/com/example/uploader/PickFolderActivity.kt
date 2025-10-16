package com.example.uploader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class PickFolderActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    private val treePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
            if (uri == null) {
                Log.d(LOG_TAG, "User cancelled folder selection")
                finish()
                return@registerForActivityResult
            }

            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            prefs.edit().putString(KEY_TREE_URI, uri.toString()).apply()
            Log.d(LOG_TAG, "Persisted treeUri=$uri")

            WorkScheduler.scheduleDirectoryScan(this)
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val treeUri = prefs.getString(KEY_TREE_URI, null)
        if (treeUri.isNullOrEmpty()) {
            Log.d(LOG_TAG, "Launching SAF picker for audio directory")
            treePicker.launch(null)
        } else {
            Log.d(LOG_TAG, "Existing treeUri found, scheduling periodic work")
            WorkScheduler.scheduleDirectoryScan(this)
            finish()
        }
    }

    companion object {
        const val PREFS_NAME = "uploader"
        const val KEY_TREE_URI = "treeUri"
        private const val LOG_TAG = "PickFolderActivity"
    }
}
