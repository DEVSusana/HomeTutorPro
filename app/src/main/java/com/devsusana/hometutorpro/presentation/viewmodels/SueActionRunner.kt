package com.devsusana.hometutorpro.presentation.viewmodels

import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.usecases.IExecuteSuePendingActionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetConflictFreeSlotsUseCase
import com.devsusana.hometutorpro.domain.usecases.ISueAgent
import com.devsusana.hometutorpro.domain.usecases.implementations.sue.SueResponseFormatter
import com.devsusana.hometutorpro.presentation.sue.SueUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.ZoneId

/**
 * Handles confirmation parsing and execution of pending SUE actions, including conflict-slot fallback.
 */
internal object SueActionRunner {

    suspend fun handleConfirmation(
        transcription: String,
        actions: List<SuePendingAction>,
        uiState: MutableStateFlow<SueUiState>,
        sueAgent: ISueAgent,
        executeSuePendingActionUseCase: IExecuteSuePendingActionUseCase,
        getConflictFreeSlotsUseCase: IGetConflictFreeSlotsUseCase?,
        recordResponse: (String, String, List<SuePendingAction>) -> Unit,
        processWithAgent: suspend (String) -> Unit
    ) {
        val lower = transcription.lowercase().trim()
        when {
            SueConfirmationMatcher.isAffirmative(lower) -> {
                uiState.update { it.copy(pendingActions = emptyList()) }
                if (actions.size == 1) {
                    executePendingAction(
                        transcription, actions.first(), uiState, sueAgent,
                        executeSuePendingActionUseCase, getConflictFreeSlotsUseCase, recordResponse
                    )
                } else {
                    executeMultipleActions(transcription, actions, uiState, executeSuePendingActionUseCase, recordResponse)
                }
            }
            SueConfirmationMatcher.isNegative(lower) -> {
                uiState.update { it.copy(pendingActions = emptyList()) }
                if (lower.split("\\s+".toRegex()).size > 2) {
                    reparseOrFallback(transcription, sueAgent, recordResponse, processWithAgent)
                } else {
                    recordResponse(transcription, "De acuerdo, he cancelado la acción.", emptyList())
                }
            }
            else -> {
                val newIntentResult = sueAgent.detectActionIntent(transcription)
                if (newIntentResult != null) {
                    val (msg, nextActions) = formatPrepared(newIntentResult)
                    recordResponse(transcription, msg, nextActions)
                } else {
                    recordResponse(transcription, "No he entendido. Di «sí» para confirmar o «no» para cancelar.", uiState.value.pendingActions)
                }
            }
        }
    }

    suspend fun executePendingAction(
        transcription: String,
        action: SuePendingAction,
        uiState: MutableStateFlow<SueUiState>,
        sueAgent: ISueAgent,
        executeSuePendingActionUseCase: IExecuteSuePendingActionUseCase,
        getConflictFreeSlotsUseCase: IGetConflictFreeSlotsUseCase?,
        recordResponse: (String, String, List<SuePendingAction>) -> Unit
    ) {
        try {
            val executeResult = executeSuePendingActionUseCase(action)
            val response = if (executeResult is SueOperationResult.Execute.Error &&
                executeResult.domainError is DomainError.ConflictingStudent
            ) {
                sueAgent.preserveContextForConflict(action)
                val conflictDay = resolveConflictDay(action)
                val freeSlotsResult = getConflictFreeSlotsUseCase?.invoke(conflictDay)
                    ?: SueOperationResult.FreeSlots(emptyList())
                val freeSlotsText = SueResponseFormatter.formatFreeSlotsForConflict(freeSlotsResult, conflictDay)
                SueResponseFormatter.formatDomainError(executeResult.domainError, freeSlotsText)
            } else {
                SueResponseFormatter.format(executeResult)
            }
            recordResponse(transcription, response, emptyList())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            uiState.update { it.copy(errorMessage = e.message) }
            recordResponse(transcription, "Lo siento, no se pudo completar la acción.", emptyList())
        }
    }

    internal suspend fun executeMultipleActions(
        transcription: String,
        actions: List<SuePendingAction>,
        uiState: MutableStateFlow<SueUiState>,
        executeSuePendingActionUseCase: IExecuteSuePendingActionUseCase,
        recordResponse: (String, String, List<SuePendingAction>) -> Unit
    ) {
        try {
            val successCount = mutableListOf<SuePendingAction>()
            val errors = mutableListOf<String>()
            for (action in actions) {
                val executeResult = executeSuePendingActionUseCase(action)
                if (executeResult is SueOperationResult.Execute.Success) {
                    successCount.add(action)
                } else {
                    errors.add(SueResponseFormatter.format(executeResult))
                }
            }
            val response = buildString {
                if (successCount.isNotEmpty()) {
                    append("He completado con éxito ${successCount.size} de las ${actions.size} acciones solicitadas.\n")
                }
                if (errors.isNotEmpty()) {
                    append("Hubo problemas con algunas acciones:\n")
                    errors.forEach { append("- $it\n") }
                }
            }.trim()
            recordResponse(transcription, response, emptyList())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            uiState.update { it.copy(errorMessage = e.message) }
            recordResponse(transcription, "Lo siento, no se pudo completar la acción.", emptyList())
        }
    }

    private suspend fun reparseOrFallback(
        transcription: String,
        sueAgent: ISueAgent,
        recordResponse: (String, String, List<SuePendingAction>) -> Unit,
        processWithAgent: suspend (String) -> Unit
    ) {
        val newIntentResult = sueAgent.detectActionIntent(transcription)
        if (newIntentResult != null) {
            val (msg, nextActions) = formatPrepared(newIntentResult)
            recordResponse(transcription, msg, nextActions)
        } else {
            processWithAgent(transcription)
        }
    }

    private fun resolveConflictDay(action: SuePendingAction): Int? = when (action) {
        is SuePendingAction.AddExtraClass ->
            Instant.ofEpochMilli(action.date).atZone(ZoneId.systemDefault()).toLocalDate().dayOfWeek.value
        is SuePendingAction.RescheduleClass ->
            action.newDayOfWeek?.value ?: Instant.ofEpochMilli(action.newDate).atZone(ZoneId.systemDefault()).toLocalDate().dayOfWeek.value
        is SuePendingAction.CreateSchedule -> action.dayOfWeek
        else -> null
    }

    fun formatPrepared(result: SueOperationResult): Pair<String, List<SuePendingAction>> {
        val message = SueResponseFormatter.format(result)
        val nextActions = when (result) {
            is SueOperationResult.Prepare.Success -> listOf(result.action)
            is SueOperationResult.Prepare.MultipleSuccess -> result.actions
            else -> emptyList()
        }
        return message to nextActions
    }
}
