# FinOps y Observabilidad en una AI Factory

> Guía práctica de cero a experta aplicada a **HomeTutorPro** (`agents_dev/`) y extensible a tu futura **AI Factory**.

---

## 1. ¿Qué es FinOps?

**FinOps** viene de unir **Finance + DevOps**. Nació en el mundo *Cloud* (AWS, GCP, Azure) para resolver un problema clásico: cuando pasas de servidores fijos a pago por uso, **el código que escriben los ingenieros tiene impacto financiero directo e inmediato**.

En una **AI Factory**, ocurre exactamente lo mismo pero multiplicado:
* Cada iteración de un bucle ReAct envía el historial completo + el `system_prompt` + herramientas.
* Un agente atrapado en un bucle de errores de compilación puede quemar decenas de miles de tokens en segundos.
* Un `system_prompt` de 17 KB sin caché se multiplica por 20–30 turnos en cada feature.

**FinOps para IA** NO consiste en "gastar lo menos posible a costa de romper la calidad". Consiste en **maximizar el valor entregado por cada euro/dólar invertido**, midiendo la métrica reina de una fábrica:

> **Unit Economics de la AI Factory:** *Coste por Spec Aprobada y Mergeada* (`Cost per Approved Spec`).

---

## 2. Los 3 pilares de AI FinOps

### Pilar 1: Informar (Visibilidad y Telemetría)
*No puedes optimizar lo que no mides.* Antes de tocar prompts o cambiar de modelo, necesitas registrar qué ocurre en cada ejecución:
* `input_tokens`, `output_tokens` y `cached_tokens`.
* **Cache Hit Rate (%):** porcentaje de tokens de entrada que el proveedor sirvió desde caché (con ~75–90% de descuento).
* **Iteraciones y llamadas a herramientas:** detecta si el agente está dando vueltas sin avanzar.
* **Resultado real (`outcome`):** `approved`, `rejected`, `error`, `max_iterations_rejected` y veredicto del `BlindReviewer`.

En `HomeTutorPro`, esto vive ahora en [`agents_dev/core/telemetry.py`](../agents_dev/core/telemetry.py) y se guarda automáticamente en `agents_dev/.telemetry/runs.jsonl` (ignorado por Git).

### Pilar 2: Optimizar (Palancas de ingeniería)
Una vez tienes datos, hay 4 palancas técnicas de alto impacto:
1. **Prefijo estable + *Just-in-Time Context*:** Lo que ya aplicamos en `AGENTS.md` + `.agents/rules/`. Mantiene el prefijo idéntico para activar *Prompt Caching* y evita cargar reglas de UI cuando solo tocas `domain/`.
2. **Determinismo antes que LLM:** Cada comprobación que hace un script (`check_code_metrics.py`, `hilt_checker.py`, bloqueo de *Scope* en `system_tools.py`, `./gradlew test`) cuesta **0 tokens**.
3. ***Model Routing* (Enrutamiento de modelos):**
   * Tareas ligeras (triaje, exploración read-only, resúmenes) → modelos rápidos/económicos (`flash-lite`, `haiku`).
   * Tareas complejas (arquitectura, debugging difícil, `BlindReviewer` crítico) → modelos frontera (`pro`, `sonnet`).
4. **Frenos duros (*Circuit Breakers*):** `max_iterations`, `max_subagents` y bloqueo de *Scope* en tiempo de escritura para cortar bucles inútiles en el turno 1.

### Pilar 3: Operar (Cruzar Coste con Calidad)
El error más común es mirar solo el precio por millón de tokens:
* Si un modelo barato cuesta 10 veces menos pero falla 3 veces seguidas (`pass@1` bajo) y requiere 25 iteraciones, **acaba saliendo más caro (en dinero y en tu tiempo)** que un modelo mejor que acierta a la primera en 6 iteraciones.
* Por eso en una AI Factory siempre se cruza el **Run Ledger** (`telemetry.py`) con los **Evals** (`eval_harness.py`): cuando cambias un prompt o un modelo, comparas *tasa de éxito vs. coste medio*.

---

## 3. Cómo funciona en `HomeTutorPro`

* **Proveedores:** [`agents_dev/providers/gemini_provider.py`](../agents_dev/providers/gemini_provider.py) y [`agents_dev/providers/anthropic_provider.py`](../agents_dev/providers/anthropic_provider.py) extraen `input_tokens`, `output_tokens` y `cached_tokens` en cada `LLMResponse`.
* **Motor:** [`agents_dev/core/engine.py`](../agents_dev/core/engine.py) acumula las métricas durante `_run_loop()` y al terminar guarda un `RunRecord` en `agents_dev/.telemetry/runs.jsonl`, mostrando un resumen en terminal:
  ```text
  📊 FinOps [approved] | iters=6 | tools=9 | tokens=14200in/1850out (cache 68.0%) | ~$0.0042 | 18.4s
  ```
* **Resumen histórico desde Python:**
  ```python
  from core.telemetry import RunLedger
  print(RunLedger().summarize())
  ```
