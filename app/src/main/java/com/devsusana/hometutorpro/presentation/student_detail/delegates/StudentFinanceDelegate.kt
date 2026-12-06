package com.devsusana.hometutorpro.presentation.student_detail.delegates

import android.app.Application
import com.devsusana.hometutorpro.R
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.domain.entities.PaymentType
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import com.devsusana.hometutorpro.domain.usecases.ICancelClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IConsolidateActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IRegisterPaymentUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IUpdateBalanceUseCase
import com.devsusana.hometutorpro.presentation.student_detail.StudentDetailState
import com.devsusana.hometutorpro.presentation.widget.ClassTimerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Delegate handling student financial operations (payments, balance updates, and class sessions)
 * for [StudentDetailViewModel].
 */
class StudentFinanceDelegate @Inject constructor(
    private val registerPaymentUseCase: IRegisterPaymentUseCase,
    private val addToBalanceUseCase: IAddToBalanceUseCase,
    private val updateBalanceUseCase: IUpdateBalanceUseCase,
    private val saveStudentUseCase: ISaveStudentUseCase,
    private val application: Application,
    private val scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase? = null,
    private val startActiveSessionUseCase: IStartActiveSessionUseCase? = null,
    private val stopActiveSessionUseCase: IStopActiveSessionUseCase? = null,
    private val getActiveSessionUseCase: IGetActiveSessionUseCase? = null,
    private val consolidateActiveSessionUseCase: IConsolidateActiveSessionUseCase? = null,
    private val cancelClassEndNotificationUseCase: ICancelClassEndNotificationUseCase? = null
) : IStudentFinanceDelegate {

    override fun registerPayment(
        professorId: String,
        studentId: String,
        amount: Double,
        paymentType: PaymentType,
        state: MutableStateFlow<StudentDetailState>,
        scope: CoroutineScope
    ) {
        scope.launch {
            val studentBefore = state.value.student
            state.value = state.value.copy(isLoading = true)
            when (val result = registerPaymentUseCase(professorId, studentId, amount, paymentType)) {
                is Result.Success -> {
                    // Prevent double-subtraction race condition:
                    // Room Flow in ViewModel may have already emitted the updated student from DB (0.0).
                    // We must calculate the target balance against the baseline before the payment,
                    // rather than subtracting again from state.value.student.
                    val baseStudent = state.value.student ?: studentBefore
                    val targetBalance = if (studentBefore != null) {
                        studentBefore.pendingBalance - amount
                    } else {
                        baseStudent?.pendingBalance ?: 0.0
                    }
                    val updatedStudent = baseStudent?.copy(
                        pendingBalance = targetBalance,
                        lastPaymentDate = System.currentTimeMillis()
                    )
                    state.value = state.value.copy(
                        student = updatedStudent,
                        isLoading = false,
                        successMessage = application.getString(R.string.student_detail_success_payment_registered, amount)
                    )
                }
                is Result.Error -> {
                    handlePaymentError(result.error, state)
                }
            }
        }
    }

    override fun updateBalance(
        professorId: String,
        studentId: String,
        newBalance: Double,
        state: MutableStateFlow<StudentDetailState>,
        scope: CoroutineScope
    ) {
        scope.launch {
            val currentStudent = state.value.student ?: return@launch
            state.value = state.value.copy(isLoading = true)
            
            // Use atomic updateBalanceUseCase instead of saveStudentUseCase
            // to avoid overwriting changes occurring in the background.
            when (updateBalanceUseCase(professorId, studentId, newBalance)) {
                is Result.Success -> {
                    val updatedStudent = currentStudent.copy(pendingBalance = newBalance)
                    state.value = state.value.copy(
                        student = updatedStudent,
                        isLoading = false,
                        isBalanceEditable = false,
                        successMessage = application.getString(R.string.student_detail_success_student_saved)
                    )
                }
                is Result.Error -> {
                    state.value = state.value.copy(
                        isLoading = false,
                        errorMessage = application.getString(R.string.student_detail_error_update_balance_failed)
                    )
                }
            }
        }
    }

    /** @inheritDoc */
    override fun startClass(
        professorId: String,
        studentId: String,
        duration: Int,
        state: MutableStateFlow<StudentDetailState>,
        scope: CoroutineScope
    ) {
        scope.launch {
            if (duration <= 0) {
                state.value = state.value.copy(errorMessage = application.getString(R.string.student_detail_error_unexpected))
                return@launch
            }

            val currentStudent = state.value.student ?: return@launch
            state.value = state.value.copy(isLoading = true)

            val activeSessionResult = getActiveSessionUseCase?.invoke()
            if (activeSessionResult is Result.Error) {
                state.value = state.value.copy(
                    isLoading = false,
                    errorMessage = application.getString(R.string.student_detail_error_unexpected)
                )
                return@launch
            }
            val ongoingSession = (activeSessionResult as? Result.Success)?.data?.takeIf { it.isOngoing }
            if (ongoingSession != null) {
                state.value = state.value.copy(
                    activeSessionStudentId = ongoingSession.studentId,
                    activeSessionStudentName = ongoingSession.studentName,
                    isLoading = false,
                    showStartClassDialog = false,
                    errorMessage = application.getString(
                        R.string.active_session_conflict_message,
                        ongoingSession.studentName
                    )
                )
                return@launch
            }

            // Defer billing and lastClassDate updates until 15 min have elapsed
            // (handled by ClassEndReceiver or stopClass consolidation).
            val sessionResult = startActiveSessionUseCase?.invoke(
                ActiveSession(
                    studentId = currentStudent.id,
                    studentName = currentStudent.name,
                    startTimeMillis = System.currentTimeMillis(),
                    durationMinutes = duration.toLong(),
                    isOngoing = true,
                    tutorId = professorId,
                    isBilled = false
                )
            )

            if (sessionResult is Result.Error) {
                state.value = state.value.copy(
                    isLoading = false,
                    errorMessage = application.getString(R.string.student_detail_error_unexpected)
                )
                return@launch
            }

            ClassTimerWidget.updateWidget(application)

            // Notification is best-effort; failure to schedule alarm must never cancel the ongoing session
            scheduleClassEndNotificationUseCase?.invoke(
                currentStudent.name,
                duration.toLong()
            )

            state.value = state.value.copy(
                activeSessionStudentId = currentStudent.id,
                activeSessionStudentName = currentStudent.name,
                isLoading = false,
                showStartClassDialog = false,
                successMessage = application.getString(R.string.student_detail_success_class_started_deferred)
            )
        }
    }

    /** @inheritDoc */
    override fun stopClass(
        state: MutableStateFlow<StudentDetailState>,
        scope: CoroutineScope,
        onSuccess: () -> Unit
    ) {
        scope.launch {
            state.value = state.value.copy(isLoading = true)
            val activeSessionResult = getActiveSessionUseCase?.invoke()
            if (activeSessionResult is Result.Error) {
                state.value = state.value.copy(
                    isLoading = false,
                    errorMessage = application.getString(R.string.student_detail_error_unexpected)
                )
                return@launch
            }
            val activeSession = (activeSessionResult as? Result.Success)?.data
            val consolidationResult = consolidateActiveSessionUseCase?.invoke(activeSession)
                ?: Result.Success(false)

            if (consolidationResult is Result.Error) {
                state.value = state.value.copy(
                    isLoading = false,
                    errorMessage = application.getString(R.string.student_detail_error_update_balance_failed)
                )
                return@launch
            }

            val wasBilled = (consolidationResult as? Result.Success)?.data == true
            val stopResult = stopActiveSessionUseCase?.invoke()
            if (stopResult is Result.Error) {
                state.value = state.value.copy(
                    isLoading = false,
                    errorMessage = application.getString(R.string.student_detail_error_unexpected)
                )
                return@launch
            }
            cancelClassEndNotificationUseCase?.invoke()
            ClassTimerWidget.updateWidget(application)

            val messageRes = if (wasBilled) {
                R.string.student_detail_success_class_stopped_billed
            } else {
                R.string.student_detail_success_class_stopped_unbilled
            }
            state.value = state.value.copy(
                activeSessionStudentId = null,
                activeSessionStudentName = null,
                isLoading = false,
                successMessage = application.getString(messageRes)
            )
            onSuccess()
        }
    }

    /** @inheritDoc */
    override fun refreshActiveSession(
        state: MutableStateFlow<StudentDetailState>,
        scope: CoroutineScope
    ) {
        scope.launch {
            val activeSession = getActiveSessionUseCase?.invoke()?.getOrNull()?.takeIf { it.isOngoing }
            state.value = state.value.copy(
                activeSessionStudentId = activeSession?.studentId,
                activeSessionStudentName = activeSession?.studentName
            )
        }
    }

    private fun handlePaymentError(error: DomainError, state: MutableStateFlow<StudentDetailState>) {
        val message = when (error) {
            DomainError.InvalidAmount -> application.getString(R.string.payment_error_invalid_amount)
            else -> application.getString(R.string.student_detail_error_payment_failed)
        }
        state.value = state.value.copy(isLoading = false, errorMessage = message)
    }
}
