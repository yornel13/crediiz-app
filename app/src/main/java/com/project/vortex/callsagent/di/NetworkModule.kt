package com.project.vortex.callsagent.di

import com.project.vortex.callsagent.BuildConfig
import com.project.vortex.callsagent.data.remote.api.AgentSettingsApi
import com.project.vortex.callsagent.data.remote.api.AppointmentsApi
import com.project.vortex.callsagent.data.remote.api.BankCatalogApi
import com.project.vortex.callsagent.data.remote.api.AuthApi
import com.project.vortex.callsagent.data.remote.api.ClientsApi
import com.project.vortex.callsagent.data.remote.api.FollowUpsApi
import com.project.vortex.callsagent.data.remote.api.RemindersApi
import com.project.vortex.callsagent.data.remote.api.SyncApi
import com.project.vortex.callsagent.data.remote.api.VoipAccountsApi
import com.project.vortex.callsagent.data.remote.interceptor.AppVersionInterceptor
import com.project.vortex.callsagent.data.remote.interceptor.AuthInterceptor
import com.project.vortex.callsagent.data.remote.interceptor.SessionInvalidationInterceptor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideMoshi(): Moshi =
        Moshi.Builder()
            // Reflection-based adapter for `Map<String, Any?>` (extraData) and DTOs
            // that don't use @JsonClass(generateAdapter = true)
            .add(KotlinJsonAdapterFactory())
            .build()

    @Provides
    @Singleton
    fun provideAppVersionInterceptor(): AppVersionInterceptor =
        AppVersionInterceptor(
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
        )

    @Provides
    @Singleton
    fun provideOkHttpClient(
        appVersionInterceptor: AppVersionInterceptor,
        authInterceptor: AuthInterceptor,
        sessionInvalidationInterceptor: SessionInvalidationInterceptor,
    ): OkHttpClient {
        val logger = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        return OkHttpClient.Builder()
            // Order matters: AuthInterceptor adds the Bearer token BEFORE
            // the request goes out; SessionInvalidationInterceptor inspects
            // the response AFTER it comes back. Both run on the application
            // chain so they see the final request/response pair.
            // AppVersionInterceptor only adds headers, so its position is
            // irrelevant to the other two; it goes first to cover every
            // request, login included.
            .addInterceptor(appVersionInterceptor)
            .addInterceptor(authInterceptor)
            .addInterceptor(sessionInvalidationInterceptor)
            .addInterceptor(logger)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(moshi: Moshi, client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    @Provides @Singleton
    fun provideClientsApi(retrofit: Retrofit): ClientsApi = retrofit.create(ClientsApi::class.java)

    @Provides @Singleton
    fun provideFollowUpsApi(retrofit: Retrofit): FollowUpsApi = retrofit.create(FollowUpsApi::class.java)

    @Provides @Singleton
    fun provideSyncApi(retrofit: Retrofit): SyncApi = retrofit.create(SyncApi::class.java)

    @Provides @Singleton
    fun provideVoipAccountsApi(retrofit: Retrofit): VoipAccountsApi =
        retrofit.create(VoipAccountsApi::class.java)

    @Provides @Singleton
    fun provideRemindersApi(retrofit: Retrofit): RemindersApi = retrofit.create(RemindersApi::class.java)

    @Provides @Singleton
    fun provideAgentSettingsApi(retrofit: Retrofit): AgentSettingsApi =
        retrofit.create(AgentSettingsApi::class.java)

    @Provides @Singleton
    fun provideBankCatalogApi(retrofit: Retrofit): BankCatalogApi =
        retrofit.create(BankCatalogApi::class.java)

    @Provides @Singleton
    fun provideAppointmentsApi(retrofit: Retrofit): AppointmentsApi =
        retrofit.create(AppointmentsApi::class.java)
}
