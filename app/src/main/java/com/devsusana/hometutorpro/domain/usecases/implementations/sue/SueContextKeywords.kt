package com.devsusana.hometutorpro.domain.usecases.implementations.sue

/**
 * Keyword matching helpers used by [SueContextBuilder] to decide which local Room context
 * blocks must be injected into the LLM prompt.
 */
internal object SueContextKeywords {

    /**
     * Checks whether [query] mentions schedules, days, times, or free slots.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if schedule context should be injected, `false` otherwise.
     */
    fun containsScheduleKeywords(query: String): Boolean =
        listOf(
            "horario", "schedule", "clase", "clases", "class",
            "lunes", "martes", "miércoles", "miercoles", "jueves", "viernes",
            "sábado", "sabado", "domingo",
            "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
            "semana", "week", "hoy", "today", "mañana", "manana", "tomorrow", "tarde", "esta tarde",
            "ayer", "esta mañana", "esta manana", "luego", "que viene", "pasado", "el próximo", "el proximo", "la próxima", "la proxima",
            "próxima clase", "proxima clase", "siguiente clase", "hueco", "libre"
        ).any { it in query }

    /**
     * Checks whether [query] asks about the next upcoming class.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if next-class keywords are detected, `false` otherwise.
     */
    fun containsNextClassKeywords(query: String): Boolean =
        listOf(
            "próxima clase", "proxima clase", "siguiente clase", "próxima", "proxima", "siguiente",
            "próximo", "proximo", "la próxima", "la proxima", "el próximo", "el proximo",
            "cuándo tengo", "cuando tengo", "cuándo es", "cuando es", "cuándo empieza", "cuando empieza",
            "a qué hora", "a que hora", "a qué hora es", "a que hora es", "a qué hora tengo", "a que hora tengo",
            "qué clase tengo", "que clase tengo", "next class"
        ).any { it in query }

    /**
     * Checks whether [query] asks for general free slots without specifying a day.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if general free-slot keywords are detected, `false` otherwise.
     */
    fun containsFreeSlotKeywords(query: String): Boolean {
        val days = listOf("lunes", "martes", "miércoles", "miercoles", "jueves", "viernes", "sábado", "sabado", "domingo", "hoy", "mañana", "manana")
        if (days.any { it in query }) {
            return false
        }
        return listOf(
            "hueco libre", "huecos libres", "día libre", "dia libre", "días libres", "dias libres",
            "tengo libre", "estoy libre", "tengo disponible", "estoy disponible",
            "espacio libre", "rato libre", "momento libre",
            "free slot", "available slot", "am i free", "am i available"
        ).any { it in query }
    }

    /**
     * Checks whether [query] asks for free slots on a specific day.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if both free-slot and day keywords are present, `false` otherwise.
     */
    fun containsFreeSlotWithDayKeywords(query: String): Boolean {
        val hasFreeIntent = listOf(
            "hueco", "huecos", "libre", "libres", "disponible", "disponibles",
            "espacio", "rato", "momento", "free", "available"
        ).any { it in query }
        val hasDay = listOf(
            "lunes", "martes", "miércoles", "miercoles", "jueves", "viernes",
            "sábado", "sabado", "domingo", "hoy", "mañana", "manana"
        ).any { it in query }
        return hasFreeIntent && hasDay
    }

    /**
     * Checks whether [query] asks about cancelled, rescheduled, or extra class exceptions.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if it is a read query about exceptions, `false` otherwise.
     */
    fun containsCancelledQueryKeywords(query: String): Boolean {
        val hasExceptionQuery = listOf(
            "cancelada", "canceladas", "cancelado", "cancelados",
            "reprogramada", "reprogramadas", "reprogramado", "reprogramados",
            "clase cancelada", "clases canceladas",
            "hay cancelada", "hay canceladas", "tengo cancelada", "tengo canceladas",
            "algo cancelado", "algo cancelada",
            "cancele", "cancelé", "he cancelado", "he cancelada",
            "anulada", "anuladas", "anulado", "anulados", "anule", "anulé",
            "cancelacion", "cancelación", "cancelaciones",
            "que cancelaciones", "qué cancelaciones", "cuales canceladas", "cuáles canceladas",
            "clase extra", "clases extra", "clases extras", "clase adicional", "clases adicionales",
            "reprogramacion", "reprogramación", "reprogramaciones", "excepciones", "excepcion", "excepción"
        ).any { it in query }

        val isActionCommand = listOf(
            "cancela ", "cancela la", "cancela el", "cancela a",
            "cancelar ", "cancelar la", "cancelar el", "cancelar a",
            "anula ", "anula la", "anula el", "anula a",
            "añade una clase extra", "pon una clase extra", "agrega una clase extra",
            "añadir clase extra", "poner clase extra"
        ).any { it in query }

        return hasExceptionQuery && !isActionCommand
    }

    /**
     * Checks whether [query] asks for the full list of students.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if general student-list keywords are detected, `false` otherwise.
     */
    fun containsAllStudentsKeywords(query: String): Boolean =
        listOf(
            "alumno", "alumnos", "estudiante", "estudiantes",
            "student", "students", "quién", "quien", "lista", "list",
            "todos", "all"
        ).any { it in query }

    /**
     * Checks whether [query] asks about balances or payments.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if balance/payment keywords are detected, `false` otherwise.
     */
    fun containsBalanceKeywords(query: String): Boolean =
        listOf(
            "saldo", "balance", "deuda", "debt", "dinero", "money",
            "cobrar", "pagar", "pago", "payment", "pendiente", "pending", "debe", "owe"
        ).any { it in query }

    /**
     * Checks whether [query] asks for the total count of active students.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if count keywords are detected, `false` otherwise.
     */
    fun containsCountKeywords(query: String): Boolean =
        listOf(
            "cuántos", "cuantos", "cuántas", "cuantas", "how many", "count",
            "total", "número", "numero", "number", "cuánta", "cuanta", "cuenta"
        ).any { it in query }

    /**
     * Checks whether [query] asks about earnings, income, or billing totals.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if finance/earnings keywords are detected, `false` otherwise.
     */
    fun isFinanceQuery(query: String): Boolean = listOf(
        "ganado", "ingresos", "facturado", "facturacion", "facturación",
        "cobrado", "recibido", "earnings", "income", "caja",
        "cuanto he ganado", "cuánto he ganado", "cuánto llevo", "cuanto llevo",
        "cuánto he cobrado", "cuanto he cobrado", "total de pagos", "pagos del mes"
    ).any { it in query }

    /**
     * Checks whether [query] asks for the global class log history.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if global class-history keywords are detected, `false` otherwise.
     */
    fun isGlobalClassHistoryQuery(query: String): Boolean = listOf(
        "cuántas clases he dado", "cuantas clases he dado",
        "total de clases", "clases del mes", "clases este mes",
        "cuántas he impartido", "cuantas he impartido",
        "histórico de clases", "historico de clases",
        "cuántas clases llevo", "cuantas clases llevo"
    ).any { it in query }

    /**
     * Checks whether [query] asks which students currently owe money.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if global debt keywords are detected, `false` otherwise.
     */
    fun isGlobalDebtQuery(query: String): Boolean = listOf(
        "no han pagado", "no ha pagado", "sin pagar",
        "pendiente de pago", "deudas pendientes", "quién debe",
        "quien debe", "who owes"
    ).any { it in query }

    /**
     * Checks whether [query] asks about shared materials or resources.
     *
     * @param query Normalized lowercase user query string.
     * @return `true` if shared-resource keywords are detected, `false` otherwise.
     */
    fun isResourceQuery(query: String): Boolean = listOf(
        "material", "materiales", "recurso", "recursos", "archivo", "archivos",
        "documento", "documentos", "pdf", "enviado", "compartido", "compartir",
        "resource", "resources", "shared"
    ).any { it in query }
}
