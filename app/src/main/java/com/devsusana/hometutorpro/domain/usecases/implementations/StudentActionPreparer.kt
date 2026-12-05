package com.devsusana.hometutorpro.domain.usecases.implementations

import com.devsusana.hometutorpro.domain.entities.AgentStudentDetail
import com.devsusana.hometutorpro.domain.entities.PaymentType
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IQueryStudentsForAgentUseCase

/**
 * Internal helper that validates and prepares confirmation actions for [StudentTools].
 */
internal object StudentActionPreparer {

    private const val MIN_HOURLY_RATE_EUROS = 0.0
    private const val MAX_HOURLY_RATE_EUROS = 500.0
    private val INTERCOM_PREFIXES = listOf("Portero:", "Código:", "Telefonillo:", "Intercom:", "Timbre:")

    /**
     * Resolves a student by name and builds a pending confirmation action.
     *
     * @param studentName Partial or full student name.
     * @param queryStudentsUseCase Query use case used to look up the student.
     * @param buildAction Factory building the [SuePendingAction] for the matched student.
     * @return Preparation result with the built action or [SueOperationResult.ErrorType.STUDENT_NOT_FOUND].
     */
    suspend fun prepareForStudent(
        studentName: String,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase,
        buildAction: (AgentStudentDetail) -> SuePendingAction
    ): SueOperationResult.Prepare {
        val match = findStudentByName(studentName, queryStudentsUseCase)
            ?: return SueOperationResult.Prepare.Error(SueOperationResult.ErrorType.STUDENT_NOT_FOUND)
        return SueOperationResult.Prepare.Success(buildAction(match))
    }

    /**
     * Prepares a start-class action or a stop-class prompt if a session is already active.
     *
     * @param studentName Target student name.
     * @param durationMinutes Requested class duration in minutes.
     * @param queryStudentsUseCase Query use case used to look up the student.
     * @param getActiveSessionUseCase Optional use case to check for ongoing sessions.
     * @return Preparation result with [SuePendingAction.StopClass], [SuePendingAction.StartClass], or error.
     */
    suspend fun prepareStartClass(
        studentName: String,
        durationMinutes: Int,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase,
        getActiveSessionUseCase: IGetActiveSessionUseCase?
    ): SueOperationResult.Prepare {
        val match = findStudentByName(studentName, queryStudentsUseCase)
            ?: return SueOperationResult.Prepare.Error(SueOperationResult.ErrorType.STUDENT_NOT_FOUND)
        val activeSession = getActiveSessionUseCase?.invoke()?.getOrNull()?.takeIf { it.isOngoing }
        val action = when {
            activeSession != null && activeSession.studentId == match.studentId ->
                SuePendingAction.StopClass(studentName = activeSession.studentName, studentId = activeSession.studentId)
            activeSession != null ->
                SuePendingAction.StartClass(
                    studentName = match.name,
                    studentId = match.studentId,
                    durationMinutes = durationMinutes,
                    activeConflictStudentName = activeSession.studentName,
                    activeConflictStudentId = activeSession.studentId
                )
            else ->
                SuePendingAction.StartClass(match.name, match.studentId, durationMinutes)
        }
        return SueOperationResult.Prepare.Success(action)
    }

    /**
     * Validates inputs and prepares a student creation confirmation action.
     *
     * @param name Student full name.
     * @param course Student course or grade.
     * @param subjects Subjects taught.
     * @param pricePerHour Hourly rate in euros.
     * @return Preparation result with [SuePendingAction.CreateStudent] or validation error.
     */
    fun prepareCreateStudent(
        name: String,
        course: String,
        subjects: String,
        pricePerHour: Double
    ): SueOperationResult.Prepare {
        if (name.isBlank()) {
            return SueOperationResult.Prepare.Error(
                SueOperationResult.ErrorType.UNKNOWN,
                "El nombre del alumno no puede estar vacío."
            )
        }
        if (pricePerHour <= MIN_HOURLY_RATE_EUROS || pricePerHour > MAX_HOURLY_RATE_EUROS) {
            return SueOperationResult.Prepare.Error(
                SueOperationResult.ErrorType.UNKNOWN,
                "El precio por hora debe ser un valor válido mayor que cero."
            )
        }
        return SueOperationResult.Prepare.Success(
            SuePendingAction.CreateStudent(name = name, course = course, subjects = subjects, pricePerHour = pricePerHour)
        )
    }

    /**
     * Prepares an address update action, preserving existing address when appending intercom info.
     *
     * @param studentName Target student name.
     * @param address New address or intercom detail.
     * @param queryStudentsUseCase Query use case used to look up the student.
     * @return Preparation result with [SuePendingAction.UpdateStudentAddress] or error.
     */
    suspend fun prepareUpdateAddressAction(
        studentName: String,
        address: String,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase
    ): SueOperationResult.Prepare {
        val match = findStudentByName(studentName, queryStudentsUseCase)
            ?: return SueOperationResult.Prepare.Error(SueOperationResult.ErrorType.STUDENT_NOT_FOUND)
        if (address.isBlank()) {
            return SueOperationResult.Prepare.Error(SueOperationResult.ErrorType.UNKNOWN, "La dirección no puede estar vacía.")
        }
        val finalAddress = if (match.address.isNotBlank() &&
            INTERCOM_PREFIXES.any { address.startsWith(it, ignoreCase = true) } &&
            !match.address.contains(address, ignoreCase = true)
        ) {
            "${match.address.trim().trimEnd(',')}, $address"
        } else {
            address
        }
        return SueOperationResult.Prepare.Success(
            SuePendingAction.UpdateStudentAddress(studentId = match.studentId, studentName = match.name, address = finalAddress)
        )
    }

    /**
     * Validates the hourly rate and prepares a price update action.
     *
     * @param studentName Target student name.
     * @param pricePerHour New hourly rate (must be in `(0.0, 500.0]`).
     * @param queryStudentsUseCase Query use case used to look up the student.
     * @return Preparation result with [SuePendingAction.UpdateStudentPrice] or error.
     */
    suspend fun prepareUpdatePriceAction(
        studentName: String,
        pricePerHour: Double,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase
    ): SueOperationResult.Prepare {
        if (pricePerHour <= MIN_HOURLY_RATE_EUROS || pricePerHour > MAX_HOURLY_RATE_EUROS) {
            return SueOperationResult.Prepare.Error(
                SueOperationResult.ErrorType.UNKNOWN,
                "El precio por hora debe ser un valor válido mayor que cero."
            )
        }
        return prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.UpdateStudentPrice(it.studentId, it.name, pricePerHour)
        }
    }

    /**
     * Validates and prepares a phone number update action.
     *
     * @param studentName Target student name.
     * @param phone New phone number.
     * @param queryStudentsUseCase Query use case used to look up the student.
     * @return Preparation result with [SuePendingAction.UpdateStudentPhone] or error.
     */
    suspend fun prepareUpdatePhoneAction(
        studentName: String,
        phone: String,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase
    ): SueOperationResult.Prepare {
        val cleanPhone = phone.trim()
        if (cleanPhone.isBlank()) {
            return SueOperationResult.Prepare.Error(SueOperationResult.ErrorType.UNKNOWN, "El teléfono no puede estar vacío.")
        }
        return prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.UpdateStudentPhone(it.studentId, it.name, cleanPhone)
        }
    }

    /**
     * Validates and prepares a course update action.
     *
     * @param studentName Target student name.
     * @param course New course or grade.
     * @param queryStudentsUseCase Query use case used to look up the student.
     * @return Preparation result with [SuePendingAction.UpdateStudentCourse] or error.
     */
    suspend fun prepareUpdateCourseAction(
        studentName: String,
        course: String,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase
    ): SueOperationResult.Prepare {
        val cleanCourse = course.trim()
        if (cleanCourse.isBlank()) {
            return SueOperationResult.Prepare.Error(SueOperationResult.ErrorType.UNKNOWN, "El curso no puede estar vacío.")
        }
        return prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.UpdateStudentCourse(it.studentId, it.name, cleanCourse)
        }
    }

    private suspend fun findStudentByName(
        studentName: String,
        queryStudentsUseCase: IQueryStudentsForAgentUseCase
    ): AgentStudentDetail? {
        val results = queryStudentsUseCase.searchByName(studentName)
        return results.firstOrNull { it.name.lowercase().contains(studentName.lowercase()) }
    }
}
