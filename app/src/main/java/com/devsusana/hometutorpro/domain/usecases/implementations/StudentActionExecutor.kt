package com.devsusana.hometutorpro.domain.usecases.implementations

import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.domain.entities.Student
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.repository.AuthRepository
import com.devsusana.hometutorpro.domain.repository.DateTimeProvider
import com.devsusana.hometutorpro.domain.repository.IWidgetUpdater
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import com.devsusana.hometutorpro.domain.usecases.IDeleteStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.IRegisterPaymentUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import kotlinx.coroutines.flow.first

/**
 * Internal executor for confirmed Sue student actions, extracted from [StudentTools]
 * to keep file sizes modular and eliminate duplicate student-update boilerplate.
 */
internal object StudentActionExecutor {

    suspend fun executeRegisterPayment(
        action: SuePendingAction.RegisterPayment,
        authRepository: AuthRepository,
        registerPaymentUseCase: IRegisterPaymentUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        return when (val result = registerPaymentUseCase(professorId, action.studentId, action.amount, action.paymentType)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    suspend fun executeAddBalance(
        action: SuePendingAction.AddBalance,
        authRepository: AuthRepository,
        addToBalanceUseCase: IAddToBalanceUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        return when (val result = addToBalanceUseCase(professorId, action.studentId, action.amount)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    suspend fun executeStartClass(
        action: SuePendingAction.StartClass,
        authRepository: AuthRepository,
        getStudentByIdUseCase: IGetStudentByIdUseCase,
        startActiveSessionUseCase: IStartActiveSessionUseCase?,
        scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
        dateTimeProvider: DateTimeProvider?,
        widgetUpdater: IWidgetUpdater?
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        val student = getStudentByIdUseCase(professorId, action.studentId).first()
            ?: return SueOperationResult.Execute.Error(DomainError.StudentNotFound)

        val sessionStartTime = dateTimeProvider?.currentTimeMillis() ?: System.currentTimeMillis()
        val sessionResult = startActiveSessionUseCase?.invoke(
            ActiveSession(
                studentId = student.id,
                studentName = student.name,
                startTimeMillis = sessionStartTime,
                durationMinutes = action.durationMinutes.toLong(),
                isOngoing = true,
                tutorId = professorId,
                isBilled = false
            )
        )
        if (sessionResult is Result.Error) {
            return SueOperationResult.Execute.Error(sessionResult.error)
        }
        widgetUpdater?.updateWidget()
        scheduleClassEndNotificationUseCase(student.name, action.durationMinutes.toLong())
        return SueOperationResult.Execute.Success(action)
    }

    suspend fun executeCreateStudent(
        action: SuePendingAction.CreateStudent,
        authRepository: AuthRepository,
        saveStudentUseCase: ISaveStudentUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        val student = Student(
            professorId = professorId,
            name = action.name,
            course = action.course.trim(),
            subjects = action.subjects.trim(),
            pricePerHour = action.pricePerHour,
            address = "No address",
            studentEmail = "${action.name.lowercase().replace(" ", "")}@example.com",
            isActive = true
        )
        return when (val result = saveStudentUseCase(professorId, student)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    suspend fun executeDeleteStudent(
        action: SuePendingAction.DeleteStudent,
        authRepository: AuthRepository,
        deleteStudentUseCase: IDeleteStudentUseCase
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        return when (val result = deleteStudentUseCase(professorId, action.studentId)) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }

    suspend fun updateStudentField(
        action: SuePendingAction,
        studentId: String,
        authRepository: AuthRepository,
        getStudentByIdUseCase: IGetStudentByIdUseCase,
        saveStudentUseCase: ISaveStudentUseCase,
        transform: (Student) -> Student
    ): SueOperationResult.Execute {
        val professorId = authRepository.currentUser.value?.uid ?: return SueOperationResult.Execute.AuthError
        val student = getStudentByIdUseCase(professorId, studentId).first()
            ?: return SueOperationResult.Execute.Error(DomainError.StudentNotFound)
        return when (val result = saveStudentUseCase(professorId, transform(student))) {
            is Result.Success -> SueOperationResult.Execute.Success(action)
            is Result.Error -> SueOperationResult.Execute.Error(result.error)
        }
    }
}
