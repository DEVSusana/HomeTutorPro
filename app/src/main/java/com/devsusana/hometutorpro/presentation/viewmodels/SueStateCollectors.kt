package com.devsusana.hometutorpro.presentation.viewmodels

import com.devsusana.hometutorpro.domain.entities.SpeechState
import com.devsusana.hometutorpro.domain.repository.SpeechService
import com.devsusana.hometutorpro.domain.usecases.IGetSueEnabledUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetSueFabVisibleUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetSueModelStatusUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetSueOnboardingCompletedUseCase
import com.devsusana.hometutorpro.domain.usecases.IManageSueInferenceUseCase
import com.devsusana.hometutorpro.presentation.sue.SueUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Attaches reactive state collectors for speech, LLM model lifecycle, and SUE preferences.
 */
internal object SueStateCollectors {

    fun collectAll(
        scope: CoroutineScope,
        uiState: MutableStateFlow<SueUiState>,
        speechService: SpeechService,
        manageSueInferenceUseCase: IManageSueInferenceUseCase,
        getSueEnabledUseCase: IGetSueEnabledUseCase,
        getSueFabVisibleUseCase: IGetSueFabVisibleUseCase,
        getSueOnboardingCompletedUseCase: IGetSueOnboardingCompletedUseCase,
        getSueModelStatusUseCase: IGetSueModelStatusUseCase,
        onTranscription: (String) -> Unit,
        onListeningStarted: () -> Unit,
        onListeningStopped: () -> Unit,
        onIdleEntered: () -> Unit,
        onIdleExited: () -> Unit
    ) {
        scope.launch {
            speechService.state.collect { state ->
                uiState.update { it.copy(speechState = state) }
                if (state == SpeechState.IDLE || state == SpeechState.SPEAKING) onListeningStopped()
                if (state == SpeechState.IDLE) onIdleEntered() else onIdleExited()
            }
        }
        scope.launch {
            speechService.transcriptions.collect { transcription ->
                onListeningStopped()
                uiState.update { it.copy(finalTranscription = transcription, partialTranscription = "") }
                onTranscription(transcription)
            }
        }
        scope.launch {
            speechService.partialTranscriptions.collect { partial ->
                uiState.update { it.copy(partialTranscription = partial) }
            }
        }
        scope.launch {
            speechService.errors.collect { error ->
                onListeningStopped()
                uiState.update { it.copy(errorMessage = error) }
            }
        }
        scope.launch {
            manageSueInferenceUseCase.isModelLoaded.collect { loaded ->
                uiState.update { it.copy(isModelLoaded = loaded) }
                if (loaded && uiState.value.isOverlayVisible && uiState.value.speechState == SpeechState.IDLE) {
                    speechService.startListening()
                    onListeningStarted()
                }
            }
        }
        scope.launch {
            manageSueInferenceUseCase.isLoading.collect { loading ->
                uiState.update { it.copy(isModelLoading = loading) }
            }
        }
        scope.launch { getSueEnabledUseCase().collect { enabled -> uiState.update { it.copy(isSueEnabled = enabled) } } }
        scope.launch { getSueFabVisibleUseCase().collect { visible -> uiState.update { it.copy(isSueFabVisible = visible) } } }
        scope.launch {
            getSueOnboardingCompletedUseCase().collect { completed ->
                uiState.update { it.copy(isSueOnboardingCompleted = completed) }
            }
        }
        scope.launch { getSueModelStatusUseCase().collect { status -> uiState.update { it.copy(modelStatus = status) } } }
    }
}
