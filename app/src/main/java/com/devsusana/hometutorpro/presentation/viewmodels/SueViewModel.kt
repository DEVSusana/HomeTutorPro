package com.devsusana.hometutorpro.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devsusana.hometutorpro.core.utils.SafeLogger
import com.devsusana.hometutorpro.domain.entities.SpeechState
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.repository.SpeechService
import com.devsusana.hometutorpro.domain.usecases.IExecuteSuePendingActionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGenerateSueResponseUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetConflictFreeSlotsUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetSueEnabledUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetSueFabVisibleUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetSueOnboardingCompletedUseCase
import com.devsusana.hometutorpro.domain.usecases.IManageSueInferenceUseCase
import com.devsusana.hometutorpro.domain.usecases.ISetSueEnabledUseCase
import com.devsusana.hometutorpro.domain.usecases.ISetSueFabVisibleUseCase
import com.devsusana.hometutorpro.domain.usecases.ISetSueOnboardingCompletedUseCase
import com.devsusana.hometutorpro.domain.usecases.ISueAgent
import com.devsusana.hometutorpro.presentation.sue.SueUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for the Sue AI agent feature.
 *
 * Orchestrates the full pipeline:
 * 1. SpeechRecognizer → User transcription.
 * 2. SueAgent → Intent detection (schedule management or normal query).
 * 3. Confirmation flow → If a pending action is detected, Sue asks for
 *    confirmation before executing. "sí" executes, "no" cancels.
 * 4. InferenceRepository → On-device LLM inference for normal queries.
 * 5. TextToSpeech → Speaks the response.
 *
 * Scoped at the navigation host level so Sue's state persists across screens.
 */
@HiltViewModel
class SueViewModel @Inject constructor(
    private val speechService: SpeechService,
    private val sueAgent: ISueAgent,
    private val generateSueResponseUseCase: IGenerateSueResponseUseCase,
    private val manageSueInferenceUseCase: IManageSueInferenceUseCase,
    private val executeSuePendingActionUseCase: IExecuteSuePendingActionUseCase,
    private val getSueEnabledUseCase: IGetSueEnabledUseCase,
    private val getSueFabVisibleUseCase: IGetSueFabVisibleUseCase,
    private val getSueOnboardingCompletedUseCase: IGetSueOnboardingCompletedUseCase,
    private val setSueEnabledUseCase: ISetSueEnabledUseCase,
    private val setSueFabVisibleUseCase: ISetSueFabVisibleUseCase,
    private val setSueOnboardingCompletedUseCase: ISetSueOnboardingCompletedUseCase,
    private val getSueModelStatusUseCase: com.devsusana.hometutorpro.domain.usecases.IGetSueModelStatusUseCase,
    private val downloadSueModelUseCase: com.devsusana.hometutorpro.domain.usecases.IDownloadSueModelUseCase,
    private val cancelSueModelDownloadUseCase: com.devsusana.hometutorpro.domain.usecases.ICancelSueModelDownloadUseCase,
    private val checkSueCompatibilityUseCase: com.devsusana.hometutorpro.domain.usecases.ICheckSueCompatibilityUseCase,
    private val getConflictFreeSlotsUseCase: IGetConflictFreeSlotsUseCase? = null
) : ViewModel() {

    private val compatibility = checkSueCompatibilityUseCase()
    private val _uiState = MutableStateFlow(SueUiState(isDeviceCompatible = compatibility.isSupported, deviceCompatibility = compatibility))
    /** UI state for Sue's overlay and FAB. */
    val uiState: StateFlow<SueUiState> = _uiState.asStateFlow()

    /** Job that resets the speech state after a timeout (Bug-fix #2). */
    private var listeningTimeoutJob: Job? = null

    /** Job that unloads the LLM model after a period of user inactivity to conserve RAM. */
    private var idleReleaseJob: Job? = null

    /** Active job for processing transcription (LLM inference or action execution). */
    private var activeProcessingJob: Job? = null

    /** Conversation history list of user query to SUE response. */
    private val conversationHistory = mutableListOf<Pair<String, String>>()

    companion object {
        private const val LISTENING_TIMEOUT_MS = 15_000L
        private const val IDLE_RELEASE_TIMEOUT_MS = 120_000L
        private const val DISMISS_RELEASE_TIMEOUT_MS = 30_000L
    }

    init {
        SueStateCollectors.collectAll(
            scope = viewModelScope,
            uiState = _uiState,
            speechService = speechService,
            manageSueInferenceUseCase = manageSueInferenceUseCase,
            getSueEnabledUseCase = getSueEnabledUseCase,
            getSueFabVisibleUseCase = getSueFabVisibleUseCase,
            getSueOnboardingCompletedUseCase = getSueOnboardingCompletedUseCase,
            getSueModelStatusUseCase = getSueModelStatusUseCase,
            onTranscription = { transcription ->
                activeProcessingJob?.cancel()
                activeProcessingJob = viewModelScope.launch { handleTranscription(transcription) }
            },
            onListeningStarted = ::startListeningTimeout,
            onListeningStopped = ::cancelListeningTimeout,
            onIdleEntered = { startIdleReleaseTimer() },
            onIdleExited = ::cancelIdleReleaseTimer
        )
    }

    /**
     * Activates Sue from the initial onboarding dialog.
     */
    fun enableSueFromOnboarding() {
        viewModelScope.launch {
            setSueEnabledUseCase(true)
            setSueFabVisibleUseCase(true)
            setSueOnboardingCompletedUseCase(true)
            if (_uiState.value.modelStatus !is com.devsusana.hometutorpro.domain.entities.SueModelStatus.Downloaded) {
                downloadModel()
            }
        }
    }

    /**
     * Sets classic mode from the initial onboarding dialog (disabling Sue and hiding FAB).
     */
    fun disableSueFromOnboarding() {
        viewModelScope.launch {
            setSueEnabledUseCase(false)
            setSueFabVisibleUseCase(false)
            setSueOnboardingCompletedUseCase(true)
        }
    }

    /**
     * Handles FAB tap: starts/stops listening, stops speaking, or reveals overlay.
     */
    fun onFabClick() {
        _uiState.update { currentState ->
            SueOverlayHelper.onFabClick(
                currentState = currentState,
                speechService = speechService,
                sueAgent = sueAgent,
                resetConversationHistory = { conversationHistory.clear() },
                cancelIdleReleaseTimer = ::cancelIdleReleaseTimer,
                preloadModel = { preloadModel() },
                startListeningTimeout = ::startListeningTimeout,
                cancelListeningTimeout = ::cancelListeningTimeout
            )
        }
    }

    fun onSuggestionClick(suggestion: String) {
        cancelListeningTimeout()
        speechService.stopListening()
        _uiState.update { it.copy(finalTranscription = suggestion, partialTranscription = "") }
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch { handleTranscription(suggestion) }
    }

    /** Dismisses the overlay and stops any active operations. */
    fun onDismiss() {
        _uiState.update { currentState ->
            SueOverlayHelper.onDismiss(
                currentState = currentState,
                speechService = speechService,
                sueAgent = sueAgent,
                resetConversationHistory = { conversationHistory.clear() },
                cancelProcessing = { activeProcessingJob?.cancel(); activeProcessingJob = null },
                cancelListeningTimeout = ::cancelListeningTimeout,
                startIdleReleaseTimer = { startIdleReleaseTimer(DISMISS_RELEASE_TIMEOUT_MS) }
            )
        }
    }

    /**
     * Executes the pending action when the user clicks 'Confirm' manually.
     */
    fun onConfirmAction() {
        val actions = _uiState.value.pendingActions
        if (actions.isEmpty()) return
        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch {
            _uiState.update { it.copy(pendingActions = emptyList()) }
            if (actions.size == 1) {
                SueActionRunner.executePendingAction(
                    "Confirmación manual", actions.first(), _uiState, sueAgent,
                    executeSuePendingActionUseCase, getConflictFreeSlotsUseCase, ::recordAgentResponse
                )
            } else {
                SueActionRunner.executeMultipleActions(
                    "Confirmación manual", actions, _uiState, executeSuePendingActionUseCase, ::recordAgentResponse
                )
            }
        }
    }

    /** Cancels the pending action when the user clicks 'Cancel' manually. */
    fun onCancelAction() {
        activeProcessingJob?.cancel()
        activeProcessingJob = null
        recordAgentResponse("Cancelación manual", "De acuerdo, he cancelado la acción.", emptyList())
    }

    /** Clears any displayed error message and resets speech state if needed. */
    fun onErrorDismissed() {
        if (_uiState.value.speechState == SpeechState.ERROR) speechService.resetState()
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        cancelIdleReleaseTimer()
        cancelListeningTimeout()
        speechService.release()
        manageSueInferenceUseCase.release()
    }

    private fun startIdleReleaseTimer(timeoutMs: Long = IDLE_RELEASE_TIMEOUT_MS) {
        cancelIdleReleaseTimer()
        idleReleaseJob = viewModelScope.launch {
            delay(timeoutMs)
            SafeLogger.d("SueVM", "Idle timeout reached ($timeoutMs ms): releasing LLM model to free RAM.")
            manageSueInferenceUseCase.release()
        }
    }

    private fun cancelIdleReleaseTimer() { idleReleaseJob?.cancel(); idleReleaseJob = null }

    private fun preloadModel(delayMs: Long = 0) {
        viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            manageSueInferenceUseCase.loadModel()
        }
    }

    /** Triggers on-device model download. */
    fun downloadModel(url: String? = null) { viewModelScope.launch { downloadSueModelUseCase(url).collect { } } }

    /** Cancels an ongoing model download. */
    fun cancelModelDownload() { cancelSueModelDownloadUseCase() }

    /** Resets speech state to IDLE after [LISTENING_TIMEOUT_MS] if no transcription arrives. */
    private fun startListeningTimeout() {
        cancelListeningTimeout()
        listeningTimeoutJob = viewModelScope.launch {
            delay(LISTENING_TIMEOUT_MS)
            val state = _uiState.value.speechState
            if (state == SpeechState.LISTENING || state == SpeechState.PROCESSING) {
                speechService.resetState()
            }
        }
    }

    private fun cancelListeningTimeout() { listeningTimeoutJob?.cancel(); listeningTimeoutJob = null }

    private suspend fun handleTranscription(transcription: String) =
        SueTranscriptProcessor.handleTranscription(
            transcription, _uiState, sueAgent, generateSueResponseUseCase,
            conversationHistory, ::recordAgentResponse, ::handleConfirmation
        )

    private suspend fun handleConfirmation(transcription: String, actions: List<SuePendingAction>) =
        SueActionRunner.handleConfirmation(
            transcription, actions, _uiState, sueAgent, executeSuePendingActionUseCase,
            getConflictFreeSlotsUseCase, ::recordAgentResponse
        ) { query ->
            SueTranscriptProcessor.processWithAgent(
                query, _uiState, sueAgent, generateSueResponseUseCase, conversationHistory, ::recordAgentResponse
            )
        }

    private fun recordAgentResponse(
        transcription: String,
        response: String,
        nextActions: List<SuePendingAction>
    ) {
        conversationHistory.add(Pair(transcription, response))
        while (conversationHistory.size > 10) conversationHistory.removeAt(0)
        _uiState.update { it.copy(agentResponse = response, pendingActions = nextActions) }
        speakIfOverlayVisible(response)
    }

    private fun speakIfOverlayVisible(text: String) {
        if (_uiState.value.isOverlayVisible) {
            speechService.speak(text)
        } else {
            SafeLogger.d("SueVM", "Skipped speaking response because overlay is dismissed: '$text'")
        }
    }
}
