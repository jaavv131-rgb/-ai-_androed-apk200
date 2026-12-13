package com.example.di

import android.content.Context
import com.example.ai.LocalOfflineEngine
import com.example.ai.ShamAiRepository
import com.example.coding.CodingStudioRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.ShamDatabase
import com.example.data.remote.AccountManagementRepository
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.ShamAuthRepository
import com.example.data.remote.ShamChatRepository
import com.example.data.remote.ShamContactsRepository
import com.example.data.remote.ShamSocialManagerRepository
import com.example.data.remote.ShamVerificationAgent
import com.example.data.remote.VerificationAgentConfigStore
import com.example.data.remote.WebSearchService

class ShamContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: ShamDatabase = ShamDatabase.getInstance(appContext)
    val dao = database.shamDao()
    val settingsStore = SettingsDataStore(appContext)
    val webSearchService = WebSearchService(appContext)
    val localOfflineEngine = LocalOfflineEngine(appContext, dao)
    val aiRepository = ShamAiRepository(webSearchService, localOfflineEngine)
    val codingStudioRepository: CodingStudioRepository by lazy { CodingStudioRepository(appContext) }
    val firestoreSyncRepository: FirestoreSyncRepository by lazy { FirestoreSyncRepository(appContext) }
    val shamChatRepository: ShamChatRepository by lazy { ShamChatRepository(appContext) }
    val shamContactsRepository: ShamContactsRepository by lazy { ShamContactsRepository(appContext) }
    val shamAuthRepository: ShamAuthRepository by lazy { ShamAuthRepository(appContext) }
    val accountManagementRepository: AccountManagementRepository by lazy {
        AccountManagementRepository(appContext, settingsStore)
    }
    val socialManagerRepository: ShamSocialManagerRepository by lazy {
        ShamSocialManagerRepository(appContext, dao, aiRepository)
    }
    val verificationConfigStore: VerificationAgentConfigStore by lazy {
        VerificationAgentConfigStore(appContext)
    }
    val verificationAgent: ShamVerificationAgent by lazy {
        ShamVerificationAgent(dao, verificationConfigStore)
    }
}
