package com.devsusana.hometutorpro.presentation.viewmodels

import com.devsusana.hometutorpro.domain.entities.SpeechState
import com.devsusana.hometutorpro.domain.repository.SpeechService
import com.devsusana.hometutorpro.domain.usecases.ISueAgent
import com.devsusana.hometutorpro.presentation.sue.SueSuggestionProvider
import com.devsusana.hometutorpro.presentation.sue.SueUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Handles FAB tap state transitions for SUE's overlay and voice recognition lifecycle.
 */
internal object SueOverlayHelper {

    fun onFabClick(
        uiState: MutableStateFlow<SueUiState>,
        speechService: SpeechService,
        sueAgent: ISueAgent,
        conversationHistory: MutableList<Pair<String, String>>,
        cancelIdleReleaseTimer: () -> Unit,
        preloadModel: () -> Unit,
        startListeningTimeout: () -> Unit,
        cancelListeningTimeout: () -> Unit
    ) {
        cancelIdleReleaseTimer()
        when (uiState.value.speechState) {
            SpeechState.IDLE, SpeechState.ERROR -> {
                if (!uiState.value.isOverlayVisible) {
                    sueAgent.resetConversationContext()
                    conversationHistory.clear()
                }
                if (!uiState.value.isModelLoaded && !uiState.value.isModelLoading) {
                    preloadModel()
                }
                speechService.initializeTts()
                val suggestions = SueSuggestionProvider.getSuggestionsForTime()
                uiState.update {
                    it.copy(
                        isOverlayVisible = true,
                        errorMessage = null,
                        partialTranscription = "",
                        finalTranscription = "",
                        agentResponse = "",
                        contextualSuggestions = suggestions
                    )
                }
                speechService.startListening()
                startListeningTimeout()
            }
            SpeechState.LISTENING -> {
                cancelListeningTimeout()
                speechService.stopListening()
            }
            SpeechState.SPEAKING -> speechService.stopSpeaking()
            else -> uiState.update { it.copy(isOverlayVisible = true) }
        }
    }

    fun onDismiss(
        uiState: MutableStateFlow<SueUiState>,
        speechService: SpeechService,
        sueAgent: ISueAgent,
        conversationHistory: MutableList<Pair<String, String>>,
        cancelProcessing: () -> Unit,
        cancelListeningTimeout: () -> Unit,
        startIdleReleaseTimer: () -> Unit
    ) {
        cancelProcessing()
        sueAgent.resetConversationContext()
        conversationHistory.clear()
        cancelListeningTimeout()
        speechService.stopListening()
        speechService.stopSpeaking()
        uiState.update {
            it.copy(
                isOverlayVisible = false,
                errorMessage = null,
                pendingActions = emptyList(),
                speechState = SpeechState.IDLE
            )
        }
        startIdleReleaseTimer()
    }
}
