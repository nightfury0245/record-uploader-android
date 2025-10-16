package com.example.uploader

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException

class DirScanUploadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private val prefs =
        appContext.getSharedPreferences(PickFolderActivity.PREFS_NAME, Context.MODE_PRIVATE)
    private val contentResolver = appContext.contentResolver

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Log.d(LOG_TAG, "ScanStart")
        val treeUriString = prefs.getString(PickFolderActivity.KEY_TREE_URI, null)
        if (treeUriString.isNullOrEmpty()) {
            Log.d(LOG_TAG, "No treeUri saved; finishing without work")
            return@withContext Result.success()
        }

        val treeUri = Uri.parse(treeUriString)
        val tree = DocumentFile.fromTreeUri(applicationContext, treeUri)
        if (tree == null || !tree.isDirectory) {
            Log.d(LOG_TAG, "Persisted treeUri is no longer accessible; finishing")
            return@withContext Result.success()
        }

        val seenKeys = prefs.getStringSet(KEY_UPLOADED, emptySet())?.toMutableSet() ?: mutableSetOf()

        for (file in tree.listFiles()) {
            if (!file.isFile || !file.isAudioFile()) {
                continue
            }

            val key = buildDedupKey(file)
            if (seenKeys.contains(key)) {
                Log.d(LOG_TAG, "Skipping already uploaded ${file.name}")
                continue
            }

            try {
                uploadFile(file)
            } catch (ioe: IOException) {
                Log.d(LOG_TAG, "Retry:${file.name}:${ioe.message}")
                return@withContext Result.retry()
            } catch (se: SecurityException) {
                Log.d(LOG_TAG, "Retry:${file.name}:${se.message}")
                return@withContext Result.retry()
            }

            seenKeys.add(key)
            prefs.edit().putStringSet(KEY_UPLOADED, seenKeys).apply()
            Log.d(LOG_TAG, "Uploaded:${file.name}")
        }

        Result.success()
    }

    private fun DocumentFile.isAudioFile(): Boolean {
        val mimeType = type
        if (mimeType != null && mimeType.startsWith("audio/")) {
            return true
        }
        val extension = name?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
        return extension == "mp3" || extension == "wav"
    }

    @Throws(IOException::class)
    private fun uploadFile(file: DocumentFile) {
        val uri = file.uri
        val fileName = file.name ?: "audio.bin"
        val mimeType = file.type ?: "application/octet-stream"
        val length = file.length()

        Log.d(LOG_TAG, "Uploading:$fileName")

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("filename", fileName)
            .addFormDataPart(
                "file",
                fileName,
                object : RequestBody() {
                    override fun contentType() = mimeType.toMediaTypeOrNull()

                    override fun contentLength() = length

                    override fun writeTo(sink: BufferedSink) {
                        contentResolver.openInputStream(uri)?.use { input ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                sink.write(buffer, 0, read)
                            }
                        } ?: throw IOException("Unable to open InputStream for $uri")
                    }
                }
            )
            .build()

        val request = Request.Builder()
            .url(BACKEND_UPLOAD_URL) // Replace with your backend URL if different.
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.d(LOG_TAG, "Retry:${fileName}:http ${response.code}")
                throw IOException("Non-2xx response: ${response.code}")
            }
        }
    }

    companion object {
        private const val LOG_TAG = "DirScanUploadWorker"
        private const val KEY_UPLOADED = "uploaded"
        private val client: OkHttpClient = OkHttpClient.Builder().build()

        /**
         * Update BACKEND_UPLOAD_URL to point to your server (e.g. http://10.0.2.2:8080/files for emulator)
         */
        const val BACKEND_UPLOAD_URL = "http://10.0.2.2:8080/files"

        fun buildDedupKey(file: DocumentFile): String =
            buildDedupKey(file.name, file.length(), file.lastModified())

        fun buildDedupKey(name: String?, length: Long, lastModified: Long): String {
            val safeName = name ?: ""
            return "$safeName|$length|$lastModified"
        }
    }
}
