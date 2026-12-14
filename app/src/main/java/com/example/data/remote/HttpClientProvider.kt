package com.example.data.remote

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object HttpClientProvider {

    /**
     * Shared OkHttpClient intentionally configured WITHOUT header/query logging
     * so BYOK API keys are never exposed in logs or crash diagnostics.
     */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "FoodScanerAI/1.0 (https://foodscaner.app; support@foodscaner.app)")
                    .build()
                chain.proceed(req)
            }
            .build()
    }
}
