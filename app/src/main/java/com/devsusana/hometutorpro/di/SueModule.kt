package com.devsusana.hometutorpro.di

import com.devsusana.hometutorpro.data.repository.AgentContextRepositoryImpl
import com.devsusana.hometutorpro.data.repository.MediaPipeModelRepository
import com.devsusana.hometutorpro.data.repository.SpeechServiceImpl
import com.devsusana.hometutorpro.domain.repository.AgentContextRepository
import com.devsusana.hometutorpro.domain.repository.InferenceRepository
import com.devsusana.hometutorpro.domain.repository.SpeechService
import com.devsusana.hometutorpro.domain.usecases.IManageScheduleForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.IQuerySchedulesForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.IQueryStudentsForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.implementations.ManageScheduleForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.implementations.QuerySchedulesForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.implementations.QueryStudentsForAgentUseCase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module providing all dependencies for the Sue AI agent feature.
 *
 * Includes repository bindings and use case bindings for the agent's
 * data access layer.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SueModule {

    @Binds
    @Singleton
    abstract fun bindAgentContextRepository(
        impl: AgentContextRepositoryImpl
    ): AgentContextRepository

    @Binds
    @Singleton
    abstract fun bindInferenceRepository(
        impl: MediaPipeModelRepository
    ): InferenceRepository

    @Binds
    @Singleton
    abstract fun bindSpeechService(
        impl: SpeechServiceImpl
    ): SpeechService

    @Binds
    abstract fun bindQueryStudentsForAgentUseCase(
        impl: QueryStudentsForAgentUseCase
    ): IQueryStudentsForAgentUseCase

    @Binds
    abstract fun bindQuerySchedulesForAgentUseCase(
        impl: QuerySchedulesForAgentUseCase
    ): IQuerySchedulesForAgentUseCase

    @Binds
    abstract fun bindManageScheduleForAgentUseCase(
        impl: ManageScheduleForAgentUseCase
    ): IManageScheduleForAgentUseCase

    @Binds
    @Singleton
    abstract fun bindSueAgent(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.SueAgentImpl
    ): com.devsusana.hometutorpro.domain.usecases.ISueAgent

    @Binds
    @Singleton
    abstract fun bindSueModelRepository(
        impl: com.devsusana.hometutorpro.data.repository.SueModelRepositoryImpl
    ): com.devsusana.hometutorpro.domain.repository.SueModelRepository

    @Binds
    abstract fun bindCheckSueCompatibilityUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.CheckSueCompatibilityUseCaseImpl
    ): com.devsusana.hometutorpro.domain.usecases.ICheckSueCompatibilityUseCase

    @Binds
    abstract fun bindGetSueModelStatusUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.GetSueModelStatusUseCaseImpl
    ): com.devsusana.hometutorpro.domain.usecases.IGetSueModelStatusUseCase

    @Binds
    abstract fun bindDownloadSueModelUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.DownloadSueModelUseCaseImpl
    ): com.devsusana.hometutorpro.domain.usecases.IDownloadSueModelUseCase

    @Binds
    abstract fun bindCancelSueModelDownloadUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.CancelSueModelDownloadUseCaseImpl
    ): com.devsusana.hometutorpro.domain.usecases.ICancelSueModelDownloadUseCase

    @Binds
    abstract fun bindDeleteSueModelUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.DeleteSueModelUseCaseImpl
    ): com.devsusana.hometutorpro.domain.usecases.IDeleteSueModelUseCase

    @Binds
    abstract fun bindGenerateSueResponseUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.GenerateSueResponseUseCase
    ): com.devsusana.hometutorpro.domain.usecases.IGenerateSueResponseUseCase

    @Binds
    abstract fun bindManageSueInferenceUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.ManageSueInferenceUseCase
    ): com.devsusana.hometutorpro.domain.usecases.IManageSueInferenceUseCase

    @Binds
    @Singleton
    abstract fun bindExecuteSuePendingActionUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.ExecuteSuePendingActionUseCase
    ): com.devsusana.hometutorpro.domain.usecases.IExecuteSuePendingActionUseCase

    @Binds
    @Singleton
    abstract fun bindGetConflictFreeSlotsUseCase(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.GetConflictFreeSlotsUseCase
    ): com.devsusana.hometutorpro.domain.usecases.IGetConflictFreeSlotsUseCase

    @Binds
    @Singleton
    abstract fun bindSpanishPhoneticMatcher(
        impl: com.devsusana.hometutorpro.domain.usecases.implementations.sue.SpanishPhoneticMatcher
    ): com.devsusana.hometutorpro.domain.usecases.implementations.sue.ISpanishPhoneticMatcher

    companion object {
        @Provides
        @Singleton
        fun provideSueConversationContext(): com.devsusana.hometutorpro.domain.usecases.implementations.sue.SueConversationContext =
            com.devsusana.hometutorpro.domain.usecases.implementations.sue.SueConversationContext()
    }
}
