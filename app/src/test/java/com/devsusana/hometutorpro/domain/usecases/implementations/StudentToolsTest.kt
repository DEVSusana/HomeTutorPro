package com.devsusana.hometutorpro.domain.usecases.implementations

import com.devsusana.hometutorpro.domain.entities.User
import com.devsusana.hometutorpro.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import com.devsusana.hometutorpro.domain.core.DomainError
import com.devsusana.hometutorpro.domain.core.Result
import com.devsusana.hometutorpro.domain.entities.AgentStudentDetail
import com.devsusana.hometutorpro.domain.entities.AgentStudentSummary
import com.devsusana.hometutorpro.domain.entities.PaymentType
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction
import com.devsusana.hometutorpro.domain.entities.Student
import com.devsusana.hometutorpro.domain.usecases.IAddToBalanceUseCase
import com.devsusana.hometutorpro.domain.usecases.IQueryStudentsForAgentUseCase
import com.devsusana.hometutorpro.domain.usecases.IRegisterPaymentUseCase
import com.devsusana.hometutorpro.domain.usecases.ISaveStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IDeleteStudentUseCase
import com.devsusana.hometutorpro.domain.usecases.IGetStudentByIdUseCase
import com.devsusana.hometutorpro.domain.usecases.IScheduleClassEndNotificationUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.coVerify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [StudentTools].
 *
 * All dependencies are mocked so tests run in complete isolation.
 */
class StudentToolsTest {

    private lateinit var queryStudentsUseCase: IQueryStudentsForAgentUseCase
    private lateinit var registerPaymentUseCase: IRegisterPaymentUseCase
    private lateinit var addToBalanceUseCase: IAddToBalanceUseCase
    private lateinit var saveStudentUseCase: ISaveStudentUseCase
    private lateinit var deleteStudentUseCase: IDeleteStudentUseCase
    private lateinit var getStudentByIdUseCase: IGetStudentByIdUseCase
    private lateinit var scheduleClassEndNotificationUseCase: IScheduleClassEndNotificationUseCase
    private lateinit var getSharedResourcesUseCase: com.devsusana.hometutorpro.domain.usecases.IGetSharedResourcesUseCase
    private lateinit var agentContextRepository: com.devsusana.hometutorpro.domain.repository.AgentContextRepository
    private lateinit var studentTools: StudentTools

    private val mariaDetail = AgentStudentDetail(
        studentId = "stu-1",
        name = "María García",
        subjects = "Matemáticas",
        course = "3º ESO",
        pendingBalance = 40.0,
        lastPaymentDate = null
    )

    private val mariaSummary = AgentStudentSummary(
        name = "María García",
        subjects = "Matemáticas",
        course = "3º ESO",
        pricePerHour = 15.0,
        pendingBalance = 40.0,
        isActive = true,
        lastPaymentDate = null
    )

    private val juanDetail = AgentStudentDetail(
        studentId = "stu-2",
        name = "Juan López",
        subjects = "Inglés",
        course = "1º Bachillerato",
        pendingBalance = 0.0,
        lastPaymentDate = System.currentTimeMillis()
    )

    private val juanSummary = AgentStudentSummary(
        name = "Juan López",
        subjects = "Inglés",
        course = "1º Bachillerato",
        pricePerHour = 20.0,
        pendingBalance = 0.0,
        isActive = true,
        lastPaymentDate = System.currentTimeMillis()
    )

    private val fullStudent = Student(
        id = "stu-1",
        professorId = "prof-1",
        name = "María García",
        subjects = "Matemáticas",
        course = "3º ESO",
        pricePerHour = 15.0,
        pendingBalance = 40.0,
        isActive = true
    )

    private lateinit var authRepository: AuthRepository
    private lateinit var startActiveSessionUseCase: com.devsusana.hometutorpro.domain.usecases.IStartActiveSessionUseCase

    @Before
    fun setup() {
        queryStudentsUseCase = mockk()
        registerPaymentUseCase = mockk()
        addToBalanceUseCase = mockk()
        saveStudentUseCase = mockk()
        deleteStudentUseCase = mockk()
        getStudentByIdUseCase = mockk()
        scheduleClassEndNotificationUseCase = mockk(relaxed = true)
        authRepository = mockk()
        getSharedResourcesUseCase = mockk()
        agentContextRepository = mockk()
        startActiveSessionUseCase = mockk(relaxed = true)

        studentTools = StudentTools(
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
            startActiveSessionUseCase = startActiveSessionUseCase
        )
    }

    // ──────────────────────────────────────────────────────────────────────────
    // getActiveStudentCount
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `getActiveStudentCount returns correct count`() = runTest {
        coEvery { queryStudentsUseCase.getActiveStudentCount() } returns 7

        val result = studentTools.getActiveStudentCount()

        assertTrue(result is SueOperationResult.ActiveStudentCount)
        assertEquals(7, (result as SueOperationResult.ActiveStudentCount).count)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // extractRelevantStudent
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `extractRelevantStudent returns match for first name in query`() = runTest {
        coEvery { queryStudentsUseCase.getAllStudents() } returns listOf(mariaSummary, juanSummary)
        coEvery { queryStudentsUseCase.searchByName("María García") } returns listOf(mariaDetail)

        val result = studentTools.extractRelevantStudent("información de María")

        assertEquals(mariaDetail, result)
    }

    @Test
    fun `extractRelevantStudent returns null when name not in query`() = runTest {
        coEvery { queryStudentsUseCase.getAllStudents() } returns listOf(mariaSummary, juanSummary)

        val result = studentTools.extractRelevantStudent("cuántos alumnos tengo")

        assertNull(result)
    }

    @Test
    fun `extractRelevantStudent returns match for phonetically similar name`() = runTest {
        val christianSummary = AgentStudentSummary(
            name = "Christian Smith",
            subjects = "Math",
            course = "ESO",
            pricePerHour = 20.0,
            pendingBalance = 0.0,
            isActive = true,
            lastPaymentDate = null
        )
        val christianDetail = AgentStudentDetail(
            studentId = "stu-3",
            name = "Christian Smith",
            subjects = "Math",
            course = "ESO",
            pendingBalance = 0.0,
            lastPaymentDate = null
        )
        coEvery { queryStudentsUseCase.getAllStudents() } returns listOf(mariaSummary, juanSummary, christianSummary)
        coEvery { queryStudentsUseCase.searchByName("Christian Smith") } returns listOf(christianDetail)

        val result = studentTools.extractRelevantStudent("mueve la clase de Cristian")

        assertEquals(christianDetail, result)
    }

    @Test
    fun `extractRelevantStudent returns match for consonant skeleton similarity (Arantxa vs Arntxa)`() = runTest {
        val arntxaSummary = AgentStudentSummary(
            name = "Arntxa Mendi",
            subjects = "Math",
            course = "ESO",
            pricePerHour = 20.0,
            pendingBalance = 15.0,
            isActive = true,
            lastPaymentDate = null
        )
        val arntxaDetail = AgentStudentDetail(
            studentId = "stu-4",
            name = "Arntxa Mendi",
            subjects = "Math",
            course = "ESO",
            pendingBalance = 15.0,
            lastPaymentDate = null
        )
        coEvery { queryStudentsUseCase.getAllStudents() } returns listOf(mariaSummary, juanSummary, arntxaSummary)
        coEvery { queryStudentsUseCase.searchByName("Arntxa Mendi") } returns listOf(arntxaDetail)

        val result = studentTools.extractRelevantStudent("cuánto me debe arantxa")

        assertEquals(arntxaDetail, result)
    }

    @Test
    fun `extractRelevantStudent returns null for query containing canceladas when Claudia Serrano is present`() = runTest {
        val claudiaSummary = AgentStudentSummary(
            name = "Claudia Serrano",
            subjects = "Historia",
            course = "2º Bachillerato",
            pricePerHour = 25.0,
            pendingBalance = 0.0,
            isActive = true,
            lastPaymentDate = null
        )
        coEvery { queryStudentsUseCase.getAllStudents() } returns listOf(mariaSummary, juanSummary, claudiaSummary)

        val result1 = studentTools.extractRelevantStudent("dime las clases canceladas de esta semana")
        val result2 = studentTools.extractRelevantStudent("qué clases canceladas hay hoy")

        assertNull(result1)
        assertNull(result2)
    }

    @Test
    fun `extractRelevantStudent returns match for Claudia Serrano when explicitly requested`() = runTest {
        val claudiaSummary = AgentStudentSummary(
            name = "Claudia Serrano",
            subjects = "Historia",
            course = "2º Bachillerato",
            pricePerHour = 25.0,
            pendingBalance = 0.0,
            isActive = true,
            lastPaymentDate = null
        )
        val claudiaDetail = AgentStudentDetail(
            studentId = "stu-5",
            name = "Claudia Serrano",
            subjects = "Historia",
            course = "2º Bachillerato",
            pendingBalance = 0.0,
            lastPaymentDate = null
        )
        coEvery { queryStudentsUseCase.getAllStudents() } returns listOf(mariaSummary, juanSummary, claudiaSummary)
        coEvery { queryStudentsUseCase.searchByName("Claudia Serrano") } returns listOf(claudiaDetail)

        val result = studentTools.extractRelevantStudent("dime las clases de Claudia")

        assertEquals(claudiaDetail, result)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // prepareRegisterPayment
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `prepareRegisterPayment returns Prepare Error when student not found`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("Desconocido") } returns emptyList()

        val result = studentTools.prepareRegisterPayment("Desconocido", 20.0, PaymentType.EFFECTIVE)

        assertTrue(result is SueOperationResult.Prepare.Error)
        assertEquals(SueOperationResult.ErrorType.STUDENT_NOT_FOUND,
            (result as SueOperationResult.Prepare.Error).errorType)
    }

    @Test
    fun `prepareRegisterPayment returns Prepare Success with resolved action`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareRegisterPayment("María", 30.0, PaymentType.BIZUM)

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action
        assertTrue(action is SuePendingAction.RegisterPayment)
        val payment = action as SuePendingAction.RegisterPayment
        assertEquals("María García", payment.studentName)
        assertEquals(30.0, payment.amount, 0.001)
        assertEquals(PaymentType.BIZUM, payment.paymentType)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // executeRegisterPayment
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `executeRegisterPayment returns AuthError when no session`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(null)

        val action = SuePendingAction.RegisterPayment(
            studentName = "María García",
            studentId = "stu-1",
            amount = 30.0,
            paymentType = PaymentType.EFFECTIVE
        )

        val result = studentTools.executeRegisterPayment(action)

        assertEquals(SueOperationResult.Execute.AuthError, result)
    }

    @Test
    fun `executeRegisterPayment returns Execute Success on success`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { registerPaymentUseCase(any(), any(), any(), any()) } returns Result.Success(Unit)

        val action = SuePendingAction.RegisterPayment(
            studentName = "María García",
            studentId = "stu-1",
            amount = 30.0,
            paymentType = PaymentType.EFFECTIVE
        )

        val result = studentTools.executeRegisterPayment(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        assertEquals(action, (result as SueOperationResult.Execute.Success).action)
    }

    // ──────────────────────────────────────────────────────────────────────────
    // prepareStartClass & executeStartClass
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `prepareStartClass returns Success when student exists`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareStartClass("María", 45)

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.StartClass
        assertEquals("María García", action.studentName)
        assertEquals(45, action.durationMinutes)
    }

    @Test
    fun `executeStartClass defers billing and schedules notification`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { startActiveSessionUseCase(any()) } returns Result.Success(Unit)

        val action = SuePendingAction.StartClass(
            studentName = "María García",
            studentId = "stu-1",
            durationMinutes = 60
        )

        val result = studentTools.executeStartClass(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        // Billing is deferred until 15 min have elapsed
        coVerify(exactly = 0) { saveStudentUseCase(any(), any()) }
        coVerify { scheduleClassEndNotificationUseCase("María García", 60L) }
        coVerify { startActiveSessionUseCase(match { it.studentId == "stu-1" && !it.isBilled }) }
    }

    @Test
    fun `prepareStartClass returns StopClass when same student already has active session`() = runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val activeSession = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "stu-1",
            studentName = "María García",
            startTimeMillis = System.currentTimeMillis(),
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof-1",
            isBilled = false
        )
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)
        coEvery { getActiveSession() } returns Result.Success(activeSession)

        val toolsWithSession = StudentTools(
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
            phoneticMatcher = com.devsusana.hometutorpro.domain.usecases.implementations.sue.SpanishPhoneticMatcher(),
            startActiveSessionUseCase = startActiveSessionUseCase,
            getActiveSessionUseCase = getActiveSession
        )

        val result = toolsWithSession.prepareStartClass("María", 45)

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.StopClass
        assertEquals("stu-1", action.studentId)
        assertEquals("María García", action.studentName)
    }

    @Test
    fun `prepareStartClass sets activeConflictStudentName when different student is active`() = runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val otherSession = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "stu-other",
            studentName = "Pablo López",
            startTimeMillis = System.currentTimeMillis(),
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof-1",
            isBilled = false
        )
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)
        coEvery { getActiveSession() } returns Result.Success(otherSession)

        val toolsWithSession = StudentTools(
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
            phoneticMatcher = com.devsusana.hometutorpro.domain.usecases.implementations.sue.SpanishPhoneticMatcher(),
            startActiveSessionUseCase = startActiveSessionUseCase,
            getActiveSessionUseCase = getActiveSession
        )

        val result = toolsWithSession.prepareStartClass("María", 45)

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.StartClass
        assertEquals("Pablo López", action.activeConflictStudentName)
        assertEquals("stu-1", action.studentId)
    }

    @Test
    fun `executeStartClass aborts if an unconfirmed conflicting session started after preparation`() = runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val newlyStartedSession = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "stu-other",
            studentName = "Pablo López",
            startTimeMillis = System.currentTimeMillis(),
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof-1",
            isBilled = false
        )
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { getActiveSession() } returns Result.Success(newlyStartedSession)

        val toolsWithSession = StudentTools(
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
            phoneticMatcher = com.devsusana.hometutorpro.domain.usecases.implementations.sue.SpanishPhoneticMatcher(),
            startActiveSessionUseCase = startActiveSessionUseCase,
            getActiveSessionUseCase = getActiveSession
        )

        val unconfirmedAction = SuePendingAction.StartClass(
            studentName = "María García",
            studentId = "stu-1",
            durationMinutes = 60,
            activeConflictStudentName = null
        )

        val result = toolsWithSession.executeStartClass(unconfirmedAction)

        assertTrue(result is SueOperationResult.Execute.Error)
        coVerify(exactly = 0) { startActiveSessionUseCase(any()) }
    }

    @Test
    fun `executeStartClass aborts if active session changed from student A to student B before confirm`() = runTest {
        val getActiveSession: com.devsusana.hometutorpro.domain.usecases.IGetActiveSessionUseCase = mockk()
        val sessionB = com.devsusana.hometutorpro.domain.entities.ActiveSession(
            studentId = "stu-B",
            studentName = "Carlos Ruiz",
            startTimeMillis = System.currentTimeMillis(),
            durationMinutes = 60L,
            isOngoing = true,
            tutorId = "prof-1",
            isBilled = false
        )
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { getActiveSession() } returns Result.Success(sessionB)

        val toolsWithSession = StudentTools(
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
            phoneticMatcher = com.devsusana.hometutorpro.domain.usecases.implementations.sue.SpanishPhoneticMatcher(),
            startActiveSessionUseCase = startActiveSessionUseCase,
            getActiveSessionUseCase = getActiveSession
        )

        val confirmedForStudentA = SuePendingAction.StartClass(
            studentName = "María García",
            studentId = "stu-1",
            durationMinutes = 60,
            activeConflictStudentName = "Pablo López",
            activeConflictStudentId = "stu-A"
        )

        val result = toolsWithSession.executeStartClass(confirmedForStudentA)

        assertTrue(result is SueOperationResult.Execute.Error)
        coVerify(exactly = 0) { startActiveSessionUseCase(any()) }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // prepareCreateStudent & executeCreateStudent
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `prepareCreateStudent returns Success for valid data`() = runTest {
        val result = studentTools.prepareCreateStudent("Carlos", "ESO", "Física", 18.0)

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.CreateStudent
        assertEquals("Carlos", action.name)
        assertEquals(18.0, action.pricePerHour, 0.001)
    }

    @Test
    fun `executeCreateStudent saves student with default valid values`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { saveStudentUseCase("prof-1", any()) } returns Result.Success("stu-new")

        val action = SuePendingAction.CreateStudent("Carlos", "ESO", "Física", 18.0)

        val result = studentTools.executeCreateStudent(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { saveStudentUseCase("prof-1", withArg {
            assertEquals("Carlos", it.name)
            assertEquals("ESO", it.course)
            assertEquals("Física", it.subjects)
            assertEquals(18.0, it.pricePerHour, 0.001)
            assertEquals("No address", it.address)
            assertEquals("carlos@example.com", it.studentEmail)
        })}
    }

    @Test
    fun `executeCreateStudent preserves blank subjects without forcing General`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { saveStudentUseCase("prof-1", any()) } returns Result.Success("stu-new")

        val action = SuePendingAction.CreateStudent("Nuevo", "", "", 9.0)

        val result = studentTools.executeCreateStudent(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { saveStudentUseCase("prof-1", withArg {
            assertEquals("Nuevo", it.name)
            assertEquals("", it.course)
            assertEquals("", it.subjects)
            assertEquals(9.0, it.pricePerHour, 0.001)
        })}
    }

    // ──────────────────────────────────────────────────────────────────────────
    // prepareDeleteStudent & executeDeleteStudent
    // ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `prepareDeleteStudent returns Success for valid student`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareDeleteStudent("María")

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.DeleteStudent
        assertEquals("María García", action.studentName)
    }

    @Test
    fun `executeDeleteStudent invokes deleteStudentUseCase`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { deleteStudentUseCase("prof-1", "stu-1") } returns Result.Success(Unit)

        val action = SuePendingAction.DeleteStudent("María García", "stu-1")

        val result = studentTools.executeDeleteStudent(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { deleteStudentUseCase("prof-1", "stu-1") }
    }

    @Test
    fun `getAllSharedResources returns shared resources from usecase`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        val resources = listOf(
            com.devsusana.hometutorpro.domain.entities.SharedResource(
                id = "res1",
                studentId = "stu-1",
                professorId = "prof-1",
                fileName = "algebra.pdf",
                fileType = "pdf",
                fileSizeBytes = 2048,
                sharedVia = com.devsusana.hometutorpro.domain.entities.ShareMethod.WHATSAPP
            )
        )
        every { getSharedResourcesUseCase("prof-1") } returns flowOf(resources)

        val result = studentTools.getAllSharedResources()

        assertEquals(resources, result)
    }

    @Test
    fun `prepareUpdateAddressAction returns Success when student exists and address is valid`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareUpdateAddressAction("María", "Calle Mayor 12, Portero 4")

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.UpdateStudentAddress
        assertEquals("María García", action.studentName)
        assertEquals("stu-1", action.studentId)
        assertEquals("Calle Mayor 12, Portero 4", action.address)
    }

    @Test
    fun `prepareUpdateAddressAction appends door code when student already has address`() = runTest {
        val studentWithAddress = mariaDetail.copy(address = "Calle Luna 5")
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(studentWithAddress)

        val result = studentTools.prepareUpdateAddressAction("María", "Portero: 387")

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.UpdateStudentAddress
        assertEquals("Calle Luna 5, Portero: 387", action.address)
    }

    @Test
    fun `prepareUpdateAddressAction returns Error when student not found`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("Desconocido") } returns emptyList()

        val result = studentTools.prepareUpdateAddressAction("Desconocido", "Calle Mayor 12")

        assertTrue(result is SueOperationResult.Prepare.Error)
        assertEquals(SueOperationResult.ErrorType.STUDENT_NOT_FOUND, (result as SueOperationResult.Prepare.Error).errorType)
    }

    @Test
    fun `executeUpdateAddressAction updates student address and saves`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { saveStudentUseCase("prof-1", any()) } returns Result.Success("stu-1")

        val action = SuePendingAction.UpdateStudentAddress("stu-1", "María García", "Calle Mayor 12, Portero 4")
        val result = studentTools.executeUpdateAddressAction(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { saveStudentUseCase("prof-1", match { it.address == "Calle Mayor 12, Portero 4" }) }
    }

    @Test
    fun `prepareUpdatePriceAction returns Success when student exists and price is valid`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareUpdatePriceAction("María", 18.0)

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.UpdateStudentPrice
        assertEquals("María García", action.studentName)
        assertEquals("stu-1", action.studentId)
        assertEquals(18.0, action.pricePerHour, 0.001)
    }

    @Test
    fun `prepareUpdatePriceAction returns Error when price is zero or negative`() = runTest {
        val result = studentTools.prepareUpdatePriceAction("María", -5.0)

        assertTrue(result is SueOperationResult.Prepare.Error)
        assertEquals(SueOperationResult.ErrorType.UNKNOWN, (result as SueOperationResult.Prepare.Error).errorType)
    }

    @Test
    fun `executeUpdatePriceAction updates student price and saves`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { saveStudentUseCase("prof-1", any()) } returns Result.Success("stu-1")

        val action = SuePendingAction.UpdateStudentPrice("stu-1", "María García", 22.5)
        val result = studentTools.executeUpdatePriceAction(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { saveStudentUseCase("prof-1", match { it.pricePerHour == 22.5 }) }
    }

    @Test
    fun `prepareUpdatePhoneAction returns Success when student exists and phone is valid`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareUpdatePhoneAction("María", "612345678")

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.UpdateStudentPhone
        assertEquals("María García", action.studentName)
        assertEquals("stu-1", action.studentId)
        assertEquals("612345678", action.phone)
    }

    @Test
    fun `prepareUpdatePhoneAction returns Error when phone is blank`() = runTest {
        val result = studentTools.prepareUpdatePhoneAction("María", "   ")

        assertTrue(result is SueOperationResult.Prepare.Error)
        assertEquals(SueOperationResult.ErrorType.UNKNOWN, (result as SueOperationResult.Prepare.Error).errorType)
    }

    @Test
    fun `executeUpdatePhoneAction updates student phone and saves`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { saveStudentUseCase("prof-1", any()) } returns Result.Success("stu-1")

        val action = SuePendingAction.UpdateStudentPhone("stu-1", "María García", "612345678")
        val result = studentTools.executeUpdatePhoneAction(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { saveStudentUseCase("prof-1", match { it.studentPhone == "612345678" }) }
    }

    @Test
    fun `prepareUpdateCourseAction returns Success when student exists and course is valid`() = runTest {
        coEvery { queryStudentsUseCase.searchByName("María") } returns listOf(mariaDetail)

        val result = studentTools.prepareUpdateCourseAction("María", "2º de Bachillerato")

        assertTrue(result is SueOperationResult.Prepare.Success)
        val action = (result as SueOperationResult.Prepare.Success).action as SuePendingAction.UpdateStudentCourse
        assertEquals("María García", action.studentName)
        assertEquals("stu-1", action.studentId)
        assertEquals("2º de Bachillerato", action.course)
    }

    @Test
    fun `prepareUpdateCourseAction returns Error when course is blank`() = runTest {
        val result = studentTools.prepareUpdateCourseAction("María", "")

        assertTrue(result is SueOperationResult.Prepare.Error)
        assertEquals(SueOperationResult.ErrorType.UNKNOWN, (result as SueOperationResult.Prepare.Error).errorType)
    }

    @Test
    fun `executeUpdateCourseAction updates student course and saves`() = runTest {
        every { authRepository.currentUser } returns MutableStateFlow(User(uid = "prof-1", email = "test@example.com", displayName = "Professor"))
        coEvery { getStudentByIdUseCase("prof-1", "stu-1") } returns flowOf(fullStudent)
        coEvery { saveStudentUseCase("prof-1", any()) } returns Result.Success("stu-1")

        val action = SuePendingAction.UpdateStudentCourse("stu-1", "María García", "2º de Bachillerato")
        val result = studentTools.executeUpdateCourseAction(action)

        assertTrue(result is SueOperationResult.Execute.Success)
        coVerify { saveStudentUseCase("prof-1", match { it.course == "2º de Bachillerato" }) }
    }
}

