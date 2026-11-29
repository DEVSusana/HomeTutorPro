package com.devsusana.hometutorpro.domain.usecases.implementations.sue

import com.devsusana.hometutorpro.domain.entities.AgentScheduleSummary
import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.usecases.implementations.ScheduleTools
import com.devsusana.hometutorpro.domain.usecases.implementations.StudentTools
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Gathers student, finance, class-log, and shared-resource context blocks for [SueContextBuilder].
 */
internal class SueStudentContextGatherer(
    private val studentTools: StudentTools,
    private val scheduleTools: ScheduleTools,
    private val conversationContext: SueConversationContext
) {

    private companion object {
        val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)
    }

    /**
     * Builds finance, global history, debt, resource, and active-student context blocks.
     *
     * @param lowerQuery Normalized lowercase user query string without accents.
     * @return Formatted student/finance context block, or an empty string if not applicable.
     */
    suspend fun gatherStudentContext(lowerQuery: String): String = buildString {
        val hasSchedule = SueContextKeywords.containsScheduleKeywords(lowerQuery)

        if (SueContextKeywords.isFinanceQuery(lowerQuery)) {
            appendFinanceContext(this)
        }
        if (SueContextKeywords.isGlobalClassHistoryQuery(lowerQuery) && conversationContext.lastMentionedStudentName == null) {
            appendGlobalClassHistoryContext(this)
        }
        if (SueContextKeywords.isGlobalDebtQuery(lowerQuery) && conversationContext.lastMentionedStudentName == null) {
            appendGlobalDebtContext(this)
        }
        if (SueContextKeywords.isResourceQuery(lowerQuery) && conversationContext.lastMentionedStudentName == null) {
            appendGlobalResourceContext(this)
        }

        when {
            conversationContext.lastMentionedStudentName != null -> {
                appendActiveStudentContext(this, conversationContext.lastMentionedStudentName!!)
            }
            SueContextKeywords.containsCountKeywords(lowerQuery) -> {
                appendLine(formatResult(studentTools.getActiveStudentCount()))
            }
            SueContextKeywords.containsBalanceKeywords(lowerQuery) -> {
                appendLine(formatResult(studentTools.getStudentsWithBalance()))
            }
            SueContextKeywords.containsAllStudentsKeywords(lowerQuery) && !hasSchedule -> {
                appendLine(formatResult(studentTools.getAllStudentsSummary()))
            }
        }
    }

    private fun formatEpochDate(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(DATE_FORMATTER)

    private suspend fun appendFinanceContext(builder: StringBuilder) {
        val allTxs = studentTools.getAllTransactions()
        val studentsResult = studentTools.getAllStudentsSummary()
        val students = (studentsResult as? SueOperationResult.AllStudentsSummary)?.students ?: emptyList()
        val schedules = scheduleTools.getScheduleDetails()
        val logs = studentTools.getAllClassLogs()

        builder.appendLine("--- HISTORIAL GENERAL DE TRANSACCIONES / INGRESOS ---")
        if (allTxs.isNotEmpty()) {
            val totalEarnings = allTxs.filter { it.type == "PAYMENT" }.sumOf { it.amount }
            builder.appendLine("Total cobrado (pagos recibidos): $totalEarnings euros")
            allTxs.take(15).forEach { t ->
                val dateStr = formatEpochDate(t.timestamp)
                val typeStr = if (t.type == "PAYMENT") "PAGO" else "DEUDA"
                val payTypeStr = t.paymentType?.let { " ($it)" } ?: ""
                val sName = schedules.firstOrNull { it.studentId == t.studentId }?.studentName ?: "Alumno"
                builder.appendLine("- $dateStr: $typeStr de ${t.amount} euros$payTypeStr de $sName")
            }
        } else {
            builder.appendLine("Total cobrado (pagos recibidos): 0 euros")
            builder.appendLine("No se han registrado pagos o facturas todavía en la aplicación (el balance es cero).")
        }
        builder.appendLine("--- FIN HISTORIAL GENERAL ---")

        val balanceResult = studentTools.getStudentsWithBalance()
        if (balanceResult is SueOperationResult.StudentsWithBalance && balanceResult.students.isNotEmpty()) {
            builder.appendLine("--- DEUDAS Y SALDOS PENDIENTES DE ALUMNOS (FACTURACIÓN POR COBRAR) ---")
            balanceResult.students.forEach { s ->
                val prefix = if (s.pendingBalance < 0.0) "saldo a favor de" else "debe"
                builder.appendLine("- ${s.name}: ${"%.2f".format(Math.abs(s.pendingBalance))} euros ($prefix)")
            }
            builder.appendLine("--- FIN DEUDAS Y SALDOS ---")
        }

        builder.appendLine("--- HISTORIAL DE CLASES IMPARTIDAS (COMPLETADAS) ---")
        if (logs.isNotEmpty()) {
            logs.take(20).forEach { l ->
                val dateStr = formatEpochDate(l.date)
                val sName = schedules.firstOrNull { it.studentId == l.studentId }?.studentName ?: "Alumno"
                val studentPrice = students.firstOrNull { it.name.lowercase() == sName.lowercase() }?.pricePerHour ?: 0.0
                builder.appendLine("- $dateStr: Clase impartida a $sName de ${l.startTime} a ${l.endTime} (tarifa habitual: $studentPrice €/hora)")
            }
        } else {
            builder.appendLine("No hay registro de clases completadas o impartidas este mes.")
        }
        builder.appendLine("--- FIN HISTORIAL CLASES ---")
    }

    private suspend fun appendGlobalClassHistoryContext(builder: StringBuilder) {
        val allLogs = studentTools.getAllClassLogs()
        builder.appendLine("--- HISTORIAL GLOBAL DE CLASES IMPARTIDAS ---")
        if (allLogs.isNotEmpty()) {
            builder.appendLine("Total de clases registradas: ${allLogs.size}")
            allLogs.take(20).forEach { l ->
                builder.appendLine("- ${formatEpochDate(l.date)}: clase de ${l.startTime} a ${l.endTime}")
            }
        } else {
            builder.appendLine("Total de clases registradas: 0")
            builder.appendLine("No hay registros de asistencia ni clases finalizadas en el historial.")
        }
        builder.appendLine("--- FIN HISTORIAL GLOBAL ---")
    }

    private suspend fun appendGlobalDebtContext(builder: StringBuilder) {
        val balanceResult = studentTools.getStudentsWithBalance()
        builder.appendLine("--- ALUMNOS CON SALDO PENDIENTE ---")
        if (balanceResult is SueOperationResult.StudentsWithBalance && balanceResult.students.isNotEmpty()) {
            balanceResult.students.forEach { s ->
                builder.appendLine("- ${s.name}: ${"%.2f".format(s.pendingBalance)} € pendientes")
            }
        } else {
            builder.appendLine("Todos los alumnos están al corriente de pago. No hay deudas pendientes en este momento.")
        }
        builder.appendLine("--- FIN SALDOS PENDIENTES ---")
    }

    private suspend fun appendGlobalResourceContext(builder: StringBuilder) {
        val allResources = studentTools.getAllSharedResources()
        val schedules = scheduleTools.getScheduleDetails()
        val studentMap = schedules.associate { it.studentId to it.studentName }
        val groupedByStudent = allResources.groupBy { it.studentId }

        builder.appendLine("--- RECURSOS / MATERIALES COMPARTIDOS CON ALUMNOS ---")
        if (allResources.isNotEmpty()) {
            builder.appendLine("Total de recursos compartidos: ${allResources.size} entre ${groupedByStudent.size} alumnos.")
            if (allResources.size <= 15) {
                allResources.sortedByDescending { it.sharedAt }.forEach { r ->
                    val sName = studentMap[r.studentId] ?: "Alumno"
                    builder.appendLine("- Alumno: $sName | Archivo: ${r.fileName} (${r.fileType}) compartido el ${formatEpochDate(r.sharedAt)} vía ${r.sharedVia}")
                }
            } else {
                builder.appendLine("Desglose y resumen por alumno:")
                groupedByStudent.entries.take(20).forEach { (studentId, resList) ->
                    val sName = studentMap[studentId] ?: "Alumno"
                    val latest = resList.maxBy { it.sharedAt }
                    builder.appendLine("- $sName: ${resList.size} archivo(s) compartido(s) (el más reciente: '${latest.fileName}', ${formatEpochDate(latest.sharedAt)})")
                }
                if (groupedByStudent.size > 20) {
                    builder.appendLine("(Se muestran 20 alumnos con actividad más reciente de un total de ${groupedByStudent.size})")
                }
                builder.appendLine("Instrucción: Ofrece al profesor un resumen conciso por alumno y recuérdale que puede consultar el detalle completo de un alumno específico.")
            }
        } else {
            builder.appendLine("No se han compartido materiales, recursos ni archivos con ningún alumno todavía.")
        }
        builder.appendLine("--- FIN RECURSOS / MATERIALES COMPARTIDOS ---")
    }

    private suspend fun appendActiveStudentContext(builder: StringBuilder, currentName: String) {
        builder.appendLine(formatResult(studentTools.searchStudent(currentName)))
        val studentSchedules = scheduleTools.getSchedulesByStudentName(currentName)
        if (studentSchedules.isNotEmpty()) {
            builder.appendLine("--- WEEKLY CLASSES FOR $currentName ---")
            studentSchedules.forEach { s ->
                val summary = AgentScheduleSummary(s.studentName, s.dayOfWeek, s.startTime, s.endTime)
                builder.appendLine(formatResult(SueOperationResult.DaySchedule(s.dayOfWeek, null, listOf(summary))))
            }
            builder.appendLine("--- END OF WEEKLY CLASSES ---")
        }

        val resources = studentTools.getSharedResources(currentName)
        if (resources.isNotEmpty()) {
            builder.appendLine("--- RECURSOS COMPARTIDOS CON $currentName ---")
            resources.sortedByDescending { it.sharedAt }.take(20).forEach { r ->
                builder.appendLine("- ${r.fileName} (${r.fileType}) compartido vía ${r.sharedVia}")
            }
            if (resources.size > 20) builder.appendLine("(Se muestran los 20 recursos más recientes)")
            builder.appendLine("--- FIN RECURSOS COMPARTIDOS ---")
        }

        val logs = studentTools.getClassLogs(currentName)
        if (logs.isNotEmpty()) {
            builder.appendLine("--- CLASES COMPLETADAS PARA $currentName ---")
            builder.appendLine("Total de clases dadas: ${logs.size}")
            logs.forEach { l ->
                builder.appendLine("- Clase del ${formatEpochDate(l.date)} a las ${l.startTime} (Duración: de ${l.startTime} a ${l.endTime})")
            }
            builder.appendLine("--- FIN CLASES COMPLETADAS ---")
        }

        val txs = studentTools.getTransactions(currentName)
        if (txs.isNotEmpty()) {
            builder.appendLine("--- TRANSACCIONES / PAGOS DE $currentName ---")
            txs.forEach { t ->
                val typeStr = if (t.type == "PAYMENT") "PAGO RECIBIDO" else "DEUDA SUMADA"
                val payTypeStr = t.paymentType?.let { " ($it)" } ?: ""
                builder.appendLine("- ${formatEpochDate(t.timestamp)}: $typeStr de ${t.amount} euros$payTypeStr")
            }
            builder.appendLine("--- FIN TRANSACCIONES ---")
        }
    }

    private fun formatResult(result: SueOperationResult): String = SueResponseFormatter.format(result)
}
