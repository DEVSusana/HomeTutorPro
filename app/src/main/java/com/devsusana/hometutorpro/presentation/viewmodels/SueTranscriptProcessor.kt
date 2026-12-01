package com.devsusana.hometutorpro.presentation.viewmodels

import com.devsusana.hometutorpro.core.utils.SafeLogger
import com.devsusana.hometutorpro.domain.entities.SpeechState
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.usecases.IGenerateSueResponseUseCase
import com.devsusana.hometutorpro.domain.usecases.ISueAgent
import com.devsusana.hometutorpro.presentation.sue.SueUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

/**
 * Processes user voice transcriptions via rule-based intent detection or the on-device LLM pipeline.
 */
internal object SueTranscriptProcessor {

    private val GREETINGS = setOf(
        "hola", "hola sue", "buenos días", "buenos dias", "buenas tardes", "buenas noches", "buenas", "hey"
    )
    private val THANKS = setOf("gracias", "muchas gracias", "thank you", "thanks")

    suspend fun handleTranscription(
        transcription: String,
        uiState: MutableStateFlow<SueUiState>,
        sueAgent: ISueAgent,
        generateSueResponseUseCase: IGenerateSueResponseUseCase,
        conversationHistory: List<Pair<String, String>>,
        recordResponse: (String, String, List<SuePendingAction>) -> Unit,
        onConfirmation: suspend (String, List<SuePendingAction>) -> Unit
    ) {
        val actions = uiState.value.pendingActions
        if (actions.isNotEmpty()) {
            onConfirmation(transcription, actions)
            return
        }

        val lower = transcription.trim().lowercase()
        val isSpanish = Locale.getDefault().language.equals("es", ignoreCase = true)
        if (lower in GREETINGS) {
            val msg = if (isSpanish) "¡Hola! ¿En qué puedo ayudarte hoy?" else "Hello! How can I help you today?"
            uiState.update { it.copy(speechState = SpeechState.IDLE) }
            recordResponse(transcription, msg, emptyList())
            return
        }
        if (lower in THANKS) {
            val msg = if (isSpanish) "¡De nada! Estoy aquí para lo que necesites." else "You're welcome! I'm here to help."
            uiState.update { it.copy(speechState = SpeechState.IDLE) }
            recordResponse(transcription, msg, emptyList())
            return
        }

        val intentResult = sueAgent.detectActionIntent(transcription)
        if (intentResult != null) {
            val (msg, nextActions) = SueActionRunner.formatPrepared(intentResult)
            recordResponse(transcription, msg, nextActions)
        } else {
            processWithAgent(
                transcription, uiState, sueAgent, generateSueResponseUseCase, conversationHistory, recordResponse
            )
        }
    }

    suspend fun processWithAgent(
        transcription: String,
        uiState: MutableStateFlow<SueUiState>,
        sueAgent: ISueAgent,
        generateSueResponseUseCase: IGenerateSueResponseUseCase,
        conversationHistory: List<Pair<String, String>>,
        recordResponse: (String, String, List<SuePendingAction>) -> Unit
    ) {
        uiState.update { it.copy(speechState = SpeechState.PROCESSING) }
        try {
            val prompt = sueAgent.buildPromptWithContext(transcription, conversationHistory)
            val modelLoaded = uiState.value.isModelLoaded
            val rawResponse = if (modelLoaded) {
                generateSueResponseUseCase(prompt)
            } else {
                extractDataFromPrompt(prompt) ?: generateSueResponseUseCase(prompt).ifBlank {
                    val isSpanish = Locale.getDefault().language.equals("es", ignoreCase = true)
                    if (isSpanish) "No he encontrado datos relevantes para tu consulta." else "No relevant data found for your query."
                }
            }

            val intentResult = sueAgent.parseLlmActionResponse(rawResponse)
            if (intentResult != null) {
                val (msg, nextActions) = SueActionRunner.formatPrepared(intentResult)
                recordResponse(transcription, msg, nextActions)
            } else {
                val cleanResponse = rawResponse.replace(Regex("^(?i)sue:\\s*"), "")
                recordResponse(transcription, cleanResponse, emptyList())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            SafeLogger.e("SueVM", "Error processing agent query", e)
            uiState.update { it.copy(errorMessage = e.message) }
            recordResponse(transcription, "Lo siento, hubo un error al procesar tu consulta.", emptyList())
        }
    }

    private fun extractDataFromPrompt(prompt: String): String? {
        val tagPairs = listOf(
            "--- AVAILABLE DATA ---" to "--- END OF DATA ---",
            "--- DATOS DISPONIBLES ---" to "--- FIN DE DATOS ---"
        )
        for ((startTag, endTag) in tagPairs) {
            val start = prompt.indexOf(startTag)
            val end = prompt.indexOf(endTag)
            if (start >= 0 && end >= 0) {
                return prompt.substring(start + startTag.length, end).trim().ifBlank { null }
            }
        }
        return null
    }
}
