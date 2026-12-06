package com.devsusana.hometutorpro.domain.usecases.implementations.sue

import com.devsusana.hometutorpro.domain.entities.SueOperationResult
import com.devsusana.hometutorpro.domain.entities.SuePendingAction

/**
 * Formats confirmation prompts, preparation errors, and execution success messages
 * for [SuePendingAction] instances.
 */
internal object SuePendingActionFormatter {

    /**
     * Formats the confirmation prompt for a prepared [action].
     *
     * @param action Pending action awaiting user confirmation.
     * @param epochMillisToLabel Formatter converting epoch milliseconds to a localized date string.
     * @param dayName Formatter converting ISO day-of-week integer to a localized day name.
     * @return Localized Spanish confirmation question.
     */
    fun formatPreparationConfirmation(
        action: SuePendingAction,
        epochMillisToLabel: (Long) -> String,
        dayName: (Int) -> String
    ): String = when (action) {
        is SuePendingAction.CancelClass -> {
            val dayLabel = epochMillisToLabel(action.date)
            val classType = if (action.isExtraException) "la clase extra" else "la clase"
            "¿Confirmas que quieres cancelar $classType de ${action.studentName} " +
                "el $dayLabel de ${action.startTime} a ${action.endTime}? " +
                "Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.RescheduleClass -> {
            val originalLabel = epochMillisToLabel(action.originalDate)
            val targetLabel = epochMillisToLabel(action.newDate)
            "¿Confirmas mover la clase de ${action.studentName} del $originalLabel " +
                "al $targetLabel de ${action.newStartTime} a ${action.newEndTime}? " +
                "Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.RegisterPayment -> {
            val typeStr = if (action.paymentType.name == "BIZUM") "por Bizum" else "en efectivo"
            "¿Confirmas registrar un pago de ${action.amount} euros de ${action.studentName} $typeStr? " +
                "Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.AddBalance ->
            "¿Confirmas sumar ${action.amount} euros a la deuda de ${action.studentName}? Di sí para confirmar o no para cancelar."
        is SuePendingAction.StartClass -> {
            if (action.activeConflictStudentName != null) {
                "Ya tienes una clase activa con ${action.activeConflictStudentName}. " +
                    "¿Quieres detenerla e iniciar la clase para ${action.studentName} de ${action.durationMinutes} minutos? " +
                    "Di sí para confirmar o no para cancelar."
            } else {
                "¿Confirmas iniciar una clase para ${action.studentName} de ${action.durationMinutes} minutos? " +
                    "Di sí para confirmar o no para cancelar."
            }
        }
        is SuePendingAction.StopClass ->
            "Ya tienes una clase activa con ${action.studentName}. ¿Quieres detenerla ahora? Di sí para confirmar o no para cancelar."
        is SuePendingAction.CreateStudent -> {
            val subjectPart = if (action.subjects.isNotBlank()) " de ${action.subjects}" else ""
            "¿Confirmas crear el alumno ${action.name}$subjectPart a ${action.pricePerHour} euros la hora? Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.DeleteStudent ->
            "¿Confirmas eliminar al alumno ${action.studentName} y toda su información de forma permanente? Di sí para confirmar o no para cancelar."
        is SuePendingAction.CreateSchedule -> {
            val day = dayName(action.dayOfWeek)
            "¿Confirmas programar un horario permanente para ${action.studentName} los $day de ${action.startTime} a ${action.endTime}? Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.DeleteSchedule -> {
            val day = dayName(action.dayOfWeek)
            "¿Confirmas eliminar el horario permanente de ${action.studentName} los $day a las ${action.startTime}? Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.AddExtraClass -> {
            val dayLabel = epochMillisToLabel(action.date)
            "¿Confirmas añadir una clase extra para ${action.studentName} el $dayLabel de ${action.startTime} a ${action.endTime}? Di sí para confirmar o no para cancelar."
        }
        is SuePendingAction.UpdateStudentNotes ->
            "¿Confirmas actualizar las notas de ${action.studentName} a: '${action.notes}'? Di sí para confirmar o no para cancelar."
        is SuePendingAction.UpdateStudentAddress ->
            "¿Confirmas actualizar la dirección de ${action.studentName} a: '${action.address}'? Di sí para confirmar o no para cancelar."
        is SuePendingAction.UpdateStudentPrice ->
            "¿Confirmas actualizar el precio por hora de ${action.studentName} a ${action.pricePerHour} euros la hora? Di sí para confirmar o no para cancelar."
        is SuePendingAction.UpdateStudentPhone ->
            "¿Confirmas actualizar el teléfono de ${action.studentName} a: '${action.phone}'? Di sí para confirmar o no para cancelar."
        is SuePendingAction.UpdateStudentCourse ->
            "¿Confirmas actualizar el curso de ${action.studentName} a: '${action.course}'? Di sí para confirmar o no para cancelar."
    }

    /**
     * Formats a user-facing error message for a failed preparation [result].
     *
     * @param result Preparation error result.
     * @return Localized Spanish error message.
     */
    fun formatPreparationError(result: SueOperationResult.Prepare.Error): String {
        if (result.details != null) return result.details
        return when (result.errorType) {
            SueOperationResult.ErrorType.STUDENT_NOT_FOUND ->
                "No he encontrado ningún alumno para realizar la acción."
            SueOperationResult.ErrorType.CLASS_NOT_FOUND ->
                "No he encontrado ninguna clase para ese alumno ese día. Comprueba el nombre y el día."
            SueOperationResult.ErrorType.AUTH_ERROR ->
                "No hay sesión activa. Por favor, vuelve a iniciar sesión."
            SueOperationResult.ErrorType.UNKNOWN ->
                "No se pudo preparar la acción. Inténtalo de nuevo."
        }
    }

    /**
     * Formats the success message after executing a confirmed [action].
     *
     * @param action Executed pending action.
     * @param epochMillisToLabel Formatter converting epoch milliseconds to a localized date string.
     * @param dayName Formatter converting ISO day-of-week integer to a localized day name.
     * @return Localized Spanish confirmation message.
     */
    fun formatExecutionSuccess(
        action: SuePendingAction,
        epochMillisToLabel: (Long) -> String,
        dayName: (Int) -> String
    ): String = when (action) {
        is SuePendingAction.CancelClass -> {
            val dayLabel = epochMillisToLabel(action.date)
            val classType = if (action.isExtraException) "La clase extra" else "La clase"
            "Hecho. $classType de ${action.studentName} del $dayLabel de " +
                "${action.startTime} a ${action.endTime} ha sido cancelada. " +
                "El alumno sigue teniendo su hora habitual la semana siguiente."
        }
        is SuePendingAction.RescheduleClass -> {
            val originalLabel = epochMillisToLabel(action.originalDate)
            val targetLabel = epochMillisToLabel(action.newDate)
            "Hecho. La clase de ${action.studentName} se ha movido del " +
                "$originalLabel al $targetLabel de ${action.newStartTime} a ${action.newEndTime}. " +
                "El cambio solo afecta a esta clase. El alumno mantiene su horario habitual los demás días."
        }
        is SuePendingAction.RegisterPayment ->
            "Hecho. Se ha registrado el pago de ${action.amount} euros de ${action.studentName}."
        is SuePendingAction.AddBalance ->
            "Hecho. Se han sumado ${action.amount} euros a la cuenta de ${action.studentName}."
        is SuePendingAction.StartClass ->
            "Hecho. Se ha iniciado la clase para ${action.studentName} de ${action.durationMinutes} minutos."
        is SuePendingAction.StopClass ->
            "Hecho. Se ha detenido la clase de ${action.studentName}."
        is SuePendingAction.CreateStudent ->
            "Hecho. Se ha creado el alumno ${action.name} con tarifa de ${action.pricePerHour} euros la hora."
        is SuePendingAction.DeleteStudent ->
            "Hecho. Se ha eliminado al alumno ${action.studentName}."
        is SuePendingAction.CreateSchedule -> {
            val day = dayName(action.dayOfWeek)
            "Hecho. Se ha configurado el horario permanente para ${action.studentName} los $day de ${action.startTime} a ${action.endTime}."
        }
        is SuePendingAction.DeleteSchedule -> {
            val day = dayName(action.dayOfWeek)
            "Hecho. Se ha eliminado el horario de los $day a las ${action.startTime} de ${action.studentName}."
        }
        is SuePendingAction.AddExtraClass -> {
            val dayLabel = epochMillisToLabel(action.date)
            "Hecho. Se ha agendado la clase extra para ${action.studentName} el $dayLabel de ${action.startTime} a ${action.endTime}."
        }
        is SuePendingAction.UpdateStudentNotes ->
            "Hecho. Se han actualizado las notas de ${action.studentName}."
        is SuePendingAction.UpdateStudentAddress ->
            "Hecho. Se ha actualizado la dirección de ${action.studentName} a: ${action.address}."
        is SuePendingAction.UpdateStudentPrice ->
            "Hecho. Se ha actualizado el precio por hora de ${action.studentName} a ${action.pricePerHour} euros la hora."
        is SuePendingAction.UpdateStudentPhone ->
            "Hecho. Se ha actualizado el teléfono de ${action.studentName} a: ${action.phone}."
        is SuePendingAction.UpdateStudentCourse ->
            "Hecho. Se ha actualizado el curso de ${action.studentName} a: ${action.course}."
    }
}
