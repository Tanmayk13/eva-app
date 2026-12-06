package com.pendantmom.app.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

data class HealthResponse(
    @SerializedName("status") val status: String = "ok",
    @SerializedName("service") val service: String? = null,
    @SerializedName("transcription_engine") val transcriptionEngine: String? = null,
    @SerializedName("llm_engine") val llmEngine: String? = null
)

data class ProcessAudioResponse(
    @SerializedName("title") val title: String,
    @SerializedName("transcript") val transcript: String,
    @SerializedName("summary") val summary: String,
    @SerializedName("key_discussion_points") val keyDiscussionPoints: List<String>,
    @SerializedName("decisions_made") val decisionsMade: List<String>,
    @SerializedName("action_items") val actionItems: List<String>
)

interface PendantApiService {
    @GET
    suspend fun checkHealth(@Url fullEndpointUrl: String): HealthResponse

    @Multipart
    @POST
    suspend fun processAudio(
        @Url fullEndpointUrl: String,
        @Part audio: MultipartBody.Part,
        @Part("mode") mode: RequestBody,
        @Part("language") language: RequestBody,
        @Part("diarize") diarize: RequestBody
    ): ProcessAudioResponse

    companion object {
        fun create(): PendantApiService {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(600, TimeUnit.SECONDS)
                .writeTimeout(600, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()

            return Retrofit.Builder()
                .baseUrl("https://eva-app-sltl.onrender.com/")
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(PendantApiService::class.java)
        }
    }
}
