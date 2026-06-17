package com.cyvra.experiment.data.repository

import android.content.Context
import android.net.Uri
import com.cyvra.experiment.data.remote.CloudmersiveApi
import com.cyvra.experiment.data.remote.ScanResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

class ScanRepository @Inject constructor(
    private val api: CloudmersiveApi,
    @ApplicationContext private val context: Context
) {
    // Placeholder API Key - In production, this should be in BuildConfig
    private val API_KEY = "YOUR-CLOUDMERSIVE-API-KEY" 

    suspend fun scanApk(uri: Uri): Result<ScanResponse> {
        return withContext(Dispatchers.IO) {
            try {
                // 1. Copy URI to temp file (since we need a File object for Retrofit)
                val tempFile = File(context.cacheDir, "scan_target.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }

                // 2. Prepare Request
                val requestFile = tempFile.asRequestBody("application/vnd.android.package-archive".toMediaTypeOrNull())
                val body = MultipartBody.Part.createFormData("inputFile", tempFile.name, requestFile)

                // 3. Call API
                val response = api.scanFile(API_KEY, body)
                
                // 4. Cleanup
                // tempFile.delete() // Optional: delete now or let cache clear it

                if (response.isSuccessful && response.body() != null) {
                    Result.success(response.body()!!)
                } else {
                    Result.failure(Exception("API Error: ${response.code()}"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
