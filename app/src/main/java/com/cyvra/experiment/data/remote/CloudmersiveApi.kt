package com.cyvra.experiment.data.remote

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface CloudmersiveApi {
    @Multipart
    @POST("virus/scan/file")
    suspend fun scanFile(
        @Header("Apikey") apiKey: String,
        @Part file: MultipartBody.Part
    ): Response<ScanResponse>
}

data class ScanResponse(
    val CleanResult: Boolean,
    val FoundViruses: List<FoundVirus>?
)

data class FoundVirus(
    val FileName: String?,
    val VirusName: String?
)
