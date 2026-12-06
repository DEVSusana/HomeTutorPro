package com.devsusana.hometutorpro.presentation.viewmodels

import com.devsusana.hometutorpro.domain.entities.SpeechState
import com.devsusana.hometutorpro.domain.repository.SpeechService
import com.devsusana.hometutorpro.domain.usecases.ISueAgent
import com.devsusana.hometutorpro.presentation.sue.SueSuggestionProvider
import com.devsusana.hometutorpro.presentation.sue.SueUiState

/**
 * Handles FAB tap and dismiss state transitions for SUE's overlay and voice recognition lifecycle.
 */
internal object SueOverlayHelper {

    fun onFabClick(
        currentState: SueUiState,
        speechService: SpeechService,
        sueAgent: ISueAgent,
        resetConversationHistory: () -> Unit,
        cancelIdleReleaseTimer: () -> Unit,
        preloadModel: () -> Unit,
        startListeningTimeout: () -> Unit,
        cancelListeningTimeout: () -> Unit
    ): SueUiState {
        cancelIdleReleaseTimer()
        return when (currentState.speechState) {
            SpeechState.IDLE, SpeechState.ERROR -> {
                if (!currentState.isOverlayVisible) {
                    sueAgent.resetConversationContext()
                    resetConversationHistory()
                }
                if (!currentState.isModelLoaded && !currentState.isModelLoading) {
                    preloadModel()
                }
                speechService.initializeTts()
                val suggestions = SueSuggestionProvider.getSuggestionsForTime()
                val updatedState = currentState.copy(
                    isOverlayVisible = true,
                    errorMessage = null,
                    partialTranscription = "",
                    finalTranscription = "",
                    agentResponse = "",
                    contextualSuggestions = suggestions
                )
                speechService.startListening()
                startListeningTimeout()
                updatedState
            }
            SpeechState.LISTENING -> {
                cancelListeningTimeout()
                speechService.stopListening()
                currentState
            }
            SpeechState.SPEAKING -> {
                speechService.stopSpeaking()
                currentState
            }
            else -> currentState.copy(isOverlayVisible = true)
        }
    }

    fun onDismiss(
        currentState: SueUiState,
        speechService: SpeechService,
        sueAgent: ISueAgent,
        resetConversationHistory: () -> Unit,
        cancelProcessing: () -> Unit,
        cancelListeningTimeout: () -> Unit,
        startIdleReleaseTimer: () -> Unit
    ): SueUiState {
        cancelProcessing()
        sueAgent.resetConversationContext()
        resetConversationHistory()
        cancelListeningTimeout()
        speechService.stopListening()
        speechService.stopSpeaking()
        startIdleReleaseTimer()
        return currentState.copy(
            isOverlayVisible = false,
            errorMessage = null,
            pendingActions = emptyList(),
            speechState = SpeechState.IDLE
        )
    }
}
