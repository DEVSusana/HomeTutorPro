package com.devsusana.hometutorpro.domain.usecases.implementations

import com.devsusana.hometutorpro.domain.entities.AgentStudentDetail
import com.devsusana.hometutorpro.domain.entities.PaymentType
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.entities.Student
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.repository.AuthRepository
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import com.devsusana.hometutorpro.domain.usecases.IQueryStudentsForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.IRegisterPaymentUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IDeleteStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

import com.devsusana.hometutorpro.domain.entities.ActiveSession
import com.devsusana.hometutorpro.domain.usecases.IGetSharedResourcesUseCase
import com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase
import com.devsusana.hometutorpro.domain.usecases.IStopActiveSessionUseCase
import com.devsusana.hometutorpro.domain.repository.AgentContextRepository
import com.devsusana.hometutorpro.domain.repository.DateTimeProvider
import com.devsusana.hometutorpro.domain.repository.IWidgetUpdater
import com.devsusana.hometutorpro.domain.usecases.implementations.sue.ISpanishPhoneticMatcher
import com.devsusana.hometutorpro.domain.usecases.implementations.sue.SpanishPhoneticMatcher

/**
 * Tool definitions for student-related queries and finance operations.
 *
 * All functions are `suspend` to comply with AGENTS.md Rule 1 (Coroutines),
 * executing database I/O on background threads.
 */
class StudentTools @Inject constructor(
    private val queryStudentsUseCase: IQueryStudentsForAgentUseCase,
    private val registerPaymentUseCase: IRegisterPaymentUseCase,
    private val addToBalanceUseCase: IAddToBalanceUseCase,
    private val saveStudentUseCase: ISaveStudentUseCase,
    private val deleteStudentUseCase: IDeleteStudentUseCase,
    private val getStudentByIdUseCase: IGetStudentByIdUseCase,
    private val scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
    private val authRepository: AuthRepository,
    private val getSharedResourcesUseCase: IGetSharedResourcesUseCase,
    private val agentContextRepository: AgentContextRepository,
    private val phoneticMatcher: ISpanishPhoneticMatcher,
    private val dateTimeProvider: DateTimeProvider? = null,
    private val startActiveSessionUseCase: IStartActiveSessionUseCase? = null,
    private val stopActiveSessionUseCase: IStopActiveSessionUseCase? = null,
    private val widgetUpdater: IWidgetUpdater? = null
) {

    constructor(
        queryStudentsUseCase: IQueryStudentsForAgentUseCase,
        registerPaymentUseCase: IRegisterPaymentUseCase,
        addToBalanceUseCase: IAddToBalanceUseCase,
        saveStudentUseCase: ISaveStudentUseCase,
        deleteStudentUseCase: IDeleteStudentUseCase,
        getStudentByIdUseCase: IGetStudentByIdUseCase,
        scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase,
        authRepository: AuthRepository,
        getSharedResourcesUseCase: IGetSharedResourcesUseCase,
        agentContextRepository: AgentContextRepository,
        startActiveSessionUseCase: IStartActiveSessionUseCase? = null
    ) : this(
        queryStudentsUseCase = queryStudentsUseCase,
        registerPaymentUseCase = registerPaymentUseCase,
        addToBalanceUseCase = addToBalanceUseCase,
        saveStudentUseCase = saveStudentUseCase,
        deleteStudentUseCase = deleteStudentUseCase,
        getStudentByIdUseCase = getStudentByIdUseCase,
        scheduleClassEndNotificationUseCase = scheduleClassEndNotificationUseCase,
        authRepository = authRepository,
        getSharedResourcesUseCase = getSharedResourcesUseCase,
        agentContextRepository = agentContextRepository,
        phoneticMatcher = SpanishPhoneticMatcher(),
        dateTimeProvider = null,
        startActiveSessionUseCase = startActiveSessionUseCase,
        stopActiveSessionUseCase = null
    )

    /**
     * Returns a summary of all students.
     */
    suspend fun getAllStudentsSummary(): SueOperationResult {
        val students = queryStudentsUseCase.getAllStudents()
        return SueOperationResult.AllStudentsSummary(students)
    }

    /**
     * Searches students by name and returns their details.
     *
     * @param query Partial or full student name.
     */
    suspend fun searchStudent(query: String): SueOperationResult {
        val results = queryStudentsUseCase.searchByName(query)
        return SueOperationResult.StudentDetails(query, results)
    }

    /**
     * Returns students with non-zero pending balance.
     */
    suspend fun getStudentsWithBalance(): SueOperationResult {
        val students = queryStudentsUseCase.getStudentsWithBalance()
        return SueOperationResult.StudentsWithBalance(students)
    }

    /**
     * Extracts a matched student detail from a natural language query.
     *
     * Uses a two-pass matching strategy:
     * 1. Exact first-name word-boundary match.
     * 2. Partial match fallback (min 4 chars).
     */
    private fun normalizeName(name: String): String = phoneticMatcher.normalizeName(name)

    private fun normalizeConsonants(name: String): String = phoneticMatcher.normalizeConsonants(name)

    suspend fun extractRelevantStudent(query: String): AgentStudentDetail? {
        val students = queryStudentsUseCase.getAllStudents()
        val normalizedQuery = normalizeName(query)
        val queryWords = normalizedQuery.split(Regex("\\s+"))

        val exactMatch = students.find { student ->
            val firstName = student.name.substringBefore(" ")
            val normFirst = normalizeName(firstName)
            normFirst.length >= 3 && Regex("\\b${Regex.escape(normFirst)}\\b").containsMatchIn(normalizedQuery)
        }

        val substringMatch = exactMatch
            ?: students.find { student ->
                val firstName = student.name.substringBefore(" ")
                val normFirst = normalizeName(firstName)
                normFirst.length >= 4 && queryWords.any { it.contains(normFirst) }
            }

        // Tercer paso: Coincidencia fonética por consonantes (consonant skeleton match)
        // Permite casar "Arantxa" con "Arntxa" comparando palabra por palabra
        val matchedStudent = substringMatch
            ?: students.find { student ->
                val firstName = student.name.substringBefore(" ")
                val normFirst = normalizeConsonants(firstName)
                normFirst.length >= 3 && queryWords.any { word ->
                    normalizeConsonants(word) == normFirst
                }
            }

        return matchedStudent?.let { student ->
            queryStudentsUseCase.searchByName(student.name).firstOrNull()
        }
    }

    /**
     * Returns the count of active students.
     */
    suspend fun getActiveStudentCount(): SueOperationResult {
        val count = queryStudentsUseCase.getActiveStudentCount()
        return SueOperationResult.ActiveStudentCount(count)
    }

    suspend fun prepareRegisterPayment(studentName: String, amount: Double, paymentType: PaymentType): SueOperationResult.Prepare =
        StudentActionPreparer.prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.RegisterPayment(it.name, it.studentId, amount, paymentType)
        }

    suspend fun executeRegisterPayment(action: SuePendingAction.RegisterPayment): SueOperationResult.Execute =
        StudentActionExecutor.executeRegisterPayment(action, authRepository, registerPaymentUseCase)

    suspend fun prepareAddBalance(studentName: String, amount: Double): SueOperationResult.Prepare =
        StudentActionPreparer.prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.AddBalance(it.name, it.studentId, amount)
        }

    suspend fun executeAddBalance(action: SuePendingAction.AddBalance): SueOperationResult.Execute =
        StudentActionExecutor.executeAddBalance(action, authRepository, addToBalanceUseCase)

    suspend fun prepareStartClass(studentName: String, durationMinutes: Int): SueOperationResult.Prepare =
        StudentActionPreparer.prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.StartClass(it.name, it.studentId, durationMinutes)
        }

    suspend fun executeStartClass(action: SuePendingAction.StartClass): SueOperationResult.Execute =
        StudentActionExecutor.executeStartClass(
            action, authRepository, getStudentByIdUseCase, startActiveSessionUseCase,
            scheduleClassEndNotificationUseCase, dateTimeProvider, widgetUpdater
        )

    suspend fun prepareCreateStudent(name: String, course: String, subjects: String, pricePerHour: Double): SueOperationResult.Prepare =
        StudentActionPreparer.prepareCreateStudent(name, course, subjects, pricePerHour)

    suspend fun executeCreateStudent(action: SuePendingAction.CreateStudent): SueOperationResult.Execute =
        StudentActionExecutor.executeCreateStudent(action, authRepository, saveStudentUseCase)

    suspend fun prepareDeleteStudent(studentName: String): SueOperationResult.Prepare =
        StudentActionPreparer.prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.DeleteStudent(it.name, it.studentId)
        }

    suspend fun executeDeleteStudent(action: SuePendingAction.DeleteStudent): SueOperationResult.Execute =
        StudentActionExecutor.executeDeleteStudent(action, authRepository, deleteStudentUseCase)

    suspend fun prepareUpdateNotesAction(studentName: String, notes: String): SueOperationResult.Prepare =
        StudentActionPreparer.prepareForStudent(studentName, queryStudentsUseCase) {
            SuePendingAction.UpdateStudentNotes(it.studentId, it.name, notes)
        }

    suspend fun executeUpdateNotesAction(action: SuePendingAction.UpdateStudentNotes): SueOperationResult.Execute =
        StudentActionExecutor.updateStudentField(action, action.studentId, authRepository, getStudentByIdUseCase, saveStudentUseCase) {
            it.copy(notes = action.notes)
        }

    suspend fun prepareUpdateAddressAction(studentName: String, address: String): SueOperationResult.Prepare =
        StudentActionPreparer.prepareUpdateAddressAction(studentName, address, queryStudentsUseCase)

    suspend fun executeUpdateAddressAction(action: SuePendingAction.UpdateStudentAddress): SueOperationResult.Execute =
        StudentActionExecutor.updateStudentField(action, action.studentId, authRepository, getStudentByIdUseCase, saveStudentUseCase) {
            it.copy(address = action.address)
        }

    suspend fun prepareUpdatePriceAction(studentName: String, pricePerHour: Double): SueOperationResult.Prepare =
        StudentActionPreparer.prepareUpdatePriceAction(studentName, pricePerHour, queryStudentsUseCase)

    suspend fun executeUpdatePriceAction(action: SuePendingAction.UpdateStudentPrice): SueOperationResult.Execute =
        StudentActionExecutor.updateStudentField(action, action.studentId, authRepository, getStudentByIdUseCase, saveStudentUseCase) {
            it.copy(pricePerHour = action.pricePerHour)
        }

    suspend fun prepareUpdatePhoneAction(studentName: String, phone: String): SueOperationResult.Prepare =
        StudentActionPreparer.prepareUpdatePhoneAction(studentName, phone, queryStudentsUseCase)

    suspend fun executeUpdatePhoneAction(action: SuePendingAction.UpdateStudentPhone): SueOperationResult.Execute =
        StudentActionExecutor.updateStudentField(action, action.studentId, authRepository, getStudentByIdUseCase, saveStudentUseCase) {
            it.copy(studentPhone = action.phone)
        }

    suspend fun prepareUpdateCourseAction(studentName: String, course: String): SueOperationResult.Prepare =
        StudentActionPreparer.prepareUpdateCourseAction(studentName, course, queryStudentsUseCase)

    /**
     * Executes the update student course action.
     */
    suspend fun executeUpdateCourseAction(action: SuePendingAction.UpdateStudentCourse): SueOperationResult.Execute =
        StudentActionExecutor.updateStudentField(action, action.studentId, authRepository, getStudentByIdUseCase, saveStudentUseCase) {
            it.copy(course = action.course)
        }

    /**
     * Returns the list of resources shared with a student.
     */
    suspend fun getSharedResources(studentName: String): List<com.devsusana.hometutorpro.domain.entities.SharedResource> {
        val professorId = authRepository.currentUser.value?.uid ?: return emptyList()
        val results = queryStudentsUseCase.searchByName(studentName)
        val match = results.firstOrNull { it.name.lowercase().contains(studentName.lowercase()) } ?: return emptyList()
        return getSharedResourcesUseCase(professorId, match.studentId).first()
    }

    /**
     * Returns all resources shared with any student for the current professor.
     */
    suspend fun getAllSharedResources(): List<com.devsusana.hometutorpro.domain.entities.SharedResource> {
        val professorId = authRepository.currentUser.value?.uid ?: return emptyList()
        return getSharedResourcesUseCase(professorId).first()
    }

    /**
     * Returns the list of completed class logs for a student.
     */
    suspend fun getClassLogs(studentName: String): List<com.devsusana.hometutorpro.domain.entities.AgentClassLog> {
        val results = queryStudentsUseCase.searchByName(studentName)
        val match = results.firstOrNull { it.name.lowercase().contains(studentName.lowercase()) } ?: return emptyList()
        return agentContextRepository.getClassLogsForStudent(match.studentId)
    }

    /**
     * Returns the list of transactions for a student.
     */
    suspend fun getTransactions(studentName: String): List<com.devsusana.hometutorpro.domain.entities.AgentTransactionLog> {
        val results = queryStudentsUseCase.searchByName(studentName)
        val match = results.firstOrNull { it.name.lowercase().contains(studentName.lowercase()) } ?: return emptyList()
        return agentContextRepository.getTransactionsForStudent(match.studentId)
    }

    /**
     * Returns all transactions for the current professor.
     */
    suspend fun getAllTransactions(): List<com.devsusana.hometutorpro.domain.entities.AgentTransactionLog> {
        return agentContextRepository.getAllTransactions()
    }

    /**
     * Returns all completed class logs for the current professor across every student.
     * Used to answer global historical queries like "¿cuántas clases he dado este mes?".
     */
    suspend fun getAllClassLogs(): List<com.devsusana.hometutorpro.domain.entities.AgentClassLog> =
        agentContextRepository.getAllClassLogs()
}
