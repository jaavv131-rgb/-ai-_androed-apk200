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
import com.example.data.remote.WebSearchService

class ShamContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: ShamDatabase = ShamDatabase.getInstance(appContext)
    val dao = database.shamDao()
    val settingsStore = SettingsDataStore(appContext)
    val webSearchService = WebSearchService(appContext)
    val localModelManager = com.example.ai.LocalModelManager(appContext)
    val localOfflineEngine = LocalOfflineEngine(appContext, dao, localModelManager)
    val aiRepository = ShamAiRepository(webSearchService, localOfflineEngine)
    val codingStudioRepository: CodingStudioRepository by lazy { CodingStudioRepository(appContext) }
    val localBackupManager: com.example.utils.LocalBackupManager by lazy {
        com.example.utils.LocalBackupManager(appContext, dao, settingsStore, codingStudioRepository)
    }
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
    val shamMapsRepository: com.example.data.remote.ShamMapsRepository by lazy {
        com.example.data.remote.ShamMapsRepository(appContext, settingsStore)
    }
    val adminRepository: com.example.data.remote.AdminRepository by lazy {
        com.example.data.remote.AdminRepository(appContext)
    }
    val videoStudioRepository: com.example.video.VideoStudioRepository by lazy {
        com.example.video.VideoStudioRepository(appContext)
    }
    val effectsLibraryRepository: com.example.video.EffectsLibraryRepository by lazy {
        com.example.video.EffectsLibraryRepository(appContext)
    }
    val videoTimelineRenderer: com.example.video.VideoTimelineRenderer by lazy {
        com.example.video.VideoTimelineRenderer(appContext)
    }
    val videoMp4Exporter: com.example.video.VideoMp4Exporter by lazy {
        com.example.video.VideoMp4Exporter(appContext, videoTimelineRenderer, effectsLibraryRepository)
    }
    val videoExportManager: com.example.video.VideoExportManager by lazy {
        com.example.video.VideoExportManager()
    }
    val websiteLinkRepository: com.example.data.remote.WebsiteLinkRepository by lazy {
        com.example.data.remote.WebsiteLinkRepository(appContext)
    }
    val aiMontagePlanner: com.example.video.AiMontagePlanner by lazy {
        com.example.video.AiMontagePlanner(appContext, videoStudioRepository, effectsLibraryRepository, aiRepository)
    }
    val smartStorageEngine: com.example.storage.SmartStorageEngine by lazy {
        com.example.storage.SmartStorageEngine(appContext)
    }
    val offlineSyncManager: com.example.sync.OfflineSyncManager by lazy {
        com.example.sync.OfflineSyncManager(appContext)
    }
    val socialNetworkRepository: com.example.data.remote.SocialNetworkRepository by lazy {
        com.example.data.remote.SocialNetworkRepository(appContext, offlineSyncManager)
    }
    val ownerGovernanceRepository: com.example.data.remote.OwnerGovernanceRepository by lazy {
        com.example.data.remote.OwnerGovernanceRepository(appContext)
    }
    val loginApprovalRepository: com.example.data.remote.LoginApprovalRepository by lazy {
        com.example.data.remote.LoginApprovalRepository(appContext, ownerGovernanceRepository)
    }
    val verificationAiChecker: com.example.ai.VerificationAiChecker by lazy {
        com.example.ai.VerificationAiChecker()
    }
}
