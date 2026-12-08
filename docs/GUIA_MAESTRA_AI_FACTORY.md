# Guía Maestra de AI Factories: De Cero a Experta

> Manual técnico completo sobre ingeniería de arneses, plataformas agénticas estilo industria (Uber / Stripe / Shopify) y tu implementación real en **`ai-factory`** (`/Users/susanacordobaserrano/ai-factory`), **`HomeTutorPro`** y **`devsusana-portfolio`**.

---

## 1. Hype vs. Realidad (Criterio de Staff Engineer)

* **El hype:** *"Pulsa un botón y la IA crea y despliega una app entera sin supervisión mientras duermes."* En producción real eso no existe: sin contratos, aislamiento y verificación determinista, un agente genera deuda técnica exponencial.
* **La realidad industrial:** Una **AI Factory** no es un chat que escribe código; es una **línea de montaje automatizada** donde:
  1. Las entradas son **especificaciones cerradas** (o *Blueprints* descompuestos en *specs*).
  2. La ejecución ocurre en **entornos aislados y paralelos** (`git worktree` / contenedores).
  3. Las compuertas de calidad son **deterministas primero** (compilador, linters, tests) y **ciegas después** (`BlindReviewer` sin sesgo de confirmación).
  4. Todo queda medido en **telemetría FinOps y Evals** para que el sistema mejore cada semana (*Compounding Engineering*).

---

## 2. Las 6 Capas de una AI Factory Profesional

```mermaid
flowchart TB
    L1["Capa 1: Context Engineering<br/>AGENTS.md cacheable + JIT .agents/rules/"]
    L2["Capa 2: Contratos & Blueprints<br/>Spec cerrada o Blueprint -> N sub-specs disjuntas"]
    L3["Capa 3: Aislamiento & Paralelismo<br/>git worktree por spec + Swarm paralelo"]
    L4["Capa 4: Motor ReAct & Tool Engineering<br/>patch_file quirúrgico + Scope Guard en escritura + Circuit Breakers"]
    L5["Capa 5: Verificación Independiente & Evals<br/>Build/Test determinista + BlindReviewer + Eval Harness"]
    L6["Capa 6: Observabilidad, FinOps & Flywheel<br/>ModelRouter + RunLedger (runs.jsonl) + aprendizaje continuo"]

    L1 --> L2 --> L3 --> L4 --> L5 --> L6
    L6 -. "Nuevas reglas / nuevos casos de Eval" .-> L1
```

### Capa 1: Context Engineering (Señal vs. Ruido)
* **El problema (*Lost in the Middle*):** Cuanto más largo es un `system_prompt`, peor atiende el modelo a las reglas del medio y más caro sale cada turno del bucle ReAct.
* **Solución en 2 niveles:**
  1. **Prefijo estable (*Prompt Caching*):** Un `AGENTS.md` raíz corto (~50 líneas) e inmutable al principio del prompt. Los proveedores (Gemini, Claude) cachean ese prefijo con descuentos del 75–90% en tokens de entrada.
  2. ***Just-in-Time (JIT) Context*:** Reglas detalladas fuera del código fuente (en `.agents/rules/`), cargadas **al final** del prompt y **solo** cuando la *spec* toca esa capa (`domain/` vs. `presentation/` vs. `ui_kobweb.md`).

### Capa 2: Contratos, *Specs* y *Blueprints* (Multi-Gremio / Marca Blanca)
* **Spec unitaria (`specs/*.md`):** Contrato verificable con 4 bloques obligatorios: *Objetivo*, *Alcance (Scope: qué archivos se pueden tocar y cuáles están PROHIBIDOS)*, *Requisitos/Reglas de negocio*, *Criterios de aceptación (Given/When/Then)* y *Comandos de verificación*.
* **Blueprint (el salto de escala):** Cuando tienes un objetivo grande —como lanzar una variante **marca blanca** de `HomeTutorPro` para **Fisioterapeutas**— un *Planner/Decomposer* parte 1 Blueprint en **N *specs* con propiedad disjunta de archivos** (*disjoint file ownership*) para que varios workers puedan trabajar en paralelo sin conflictos de merge.
* **Regla de oro para Marca Blanca:** Lo repetitivo y estructurado (colores, iconos, `applicationId`, strings base) se resuelve de forma **determinista** con **Gradle Product Flavors** (0 tokens, 0 errores). La **AI Factory** entra donde sí hay lógica, flujos, tests o copy nuevo específico de cada gremio.

### Capa 3: Aislamiento y Paralelismo (`git worktree` + `Swarm`)
* Un `git worktree` crea una carpeta física aparte para otra rama compartiendo el mismo `.git` (sin clonar ni hacer `git stash`).
* Un **Swarm** lanza **N workers en paralelo**, cada uno en su propio `worktree` (`Repo-wt-slug-1`, `Repo-wt-slug-2`), ejecutando su propio ciclo `Builder → Build/Test → BlindReviewer`.
* **Por qué es vital el Scope disjunto:** Si Worker 1 y Worker 2 modifican el mismo archivo, al hacer merge tendrás conflictos. Un buen orquestador asigna *scopes* separados por worker.

### Capa 4: Motor ReAct, *Tool Engineering* y Determinismo
* **Bucle ReAct (*Reason → Act → Observe*):** El modelo razona, invoca una herramienta (`read_file`, `patch_file`, `run_command`), lee el resultado real y decide el siguiente paso hasta terminar o alcanzar `max_iterations`.
* **Regla de oro:** *Todo lo que pueda comprobarse con código determinista, NO se le pide a un LLM.* Un compilador, un linter o un script de métricas cuesta 0 tokens y acierta el 100% de las veces.
* **Hard Scope Enforcement (en tiempo de escritura):** En lugar de esperar al final para descubrir que el agente tocó archivos prohibidos, `system_tools.py` bloquea `patch_file` y `write_new_file` al instante (`SCOPE VIOLATION`) si la ruta sale del *Scope* de la *spec*.
* **Circuit Breakers:** Límites duros de iteraciones (`max_iterations`), de subagentes (`max_subagents`) y `ask_human` ante ambigüedades.

### Capa 5: Verificación Independiente y *Evals*
* **Sesgo de confirmación:** Si el mismo agente que escribió el código lo aprueba en el mismo historial, tiende a validar sus propios errores.
* **Blind Reviewer:** Un agente independiente en **contexto 100% limpio**, sin herramientas de edición y sin historial del Builder. Solo recibe:
  1. La *spec* original.
  2. El resultado real de los comandos deterministas (`./gradlew test`, `./gradlew kobwebExport`).
  3. El `git diff` real del `worktree`.
* **Unit Tests vs. Evals del Arnés (diferencia clave de entrevista):**
  * Los **Unit Tests** de Android prueban que *tu app* funciona.
  * Los **Evals** (`eval_harness.py`) prueban que *tu fábrica* funciona: ejecutan tareas congeladas de referencia para medir `pass@1`, iteraciones y coste cuando cambias de modelo o editas `AGENTS.md`.
  * *Evals deterministas/mockeados* (coste \$0, validan la lógica del arnés en CI) vs. *Live Evals* (llaman a un LLM real sobre snapshots reales para medir calidad del modelo).

### Capa 6: Observabilidad, FinOps y *Compounding Engineering*
* **Unit Economics de la AI Factory:** La métrica reina no es "el precio por millón de tokens", sino el **Coste por Spec Aprobada y Mergeada** (*Cost per Approved Spec*). Un modelo muy barato que falla 3 veces en 25 iteraciones sale más caro que un modelo mejor que acierta a la primera en 6.
* **Model Routing:** Asignar el modelo según el riesgo de la estación:
  * *Builder / Exploración:* tier rápido/económico (`gemini-3.1-flash-lite`, `haiku`).
  * *BlindReviewer / Arquitectura compleja:* tier de mayor razonamiento (`gemini-3.8-flash`, `sonnet`).
* **Run Ledger (`runs.jsonl`):** Registro por ejecución de tokens, *Cache Hit Rate*, coste estimado, duración y resultado (`approved`, `rejected`, `blind_review_failed`).
* **El Flywheel:** Cada vez que tú o el `BlindReviewer` detectáis un fallo recurrente, se convierte en una nueva regla en `.agents/rules/`, un chequeo determinista o un nuevo caso en `evals/` para que la fábrica no repita el error.
* Guía dedicada de FinOps: [`FINOPS_Y_OBSERVABILIDAD_IA.md`](./FINOPS_Y_OBSERVABILIDAD_IA.md).

---

## 3. Walkthrough Completo: Ejemplo Real de Principio a Fin

Imagina que quieres añadir una regla de negocio en `HomeTutorPro` (por ejemplo: *"No permitir programar clases en domingo salvo flag explícito"*):

1. **Contrato del proyecto (`.agents/factory.json`):**
   ```json
   {
     "name": "HomeTutorPro",
     "persona": "Senior Android Staff Engineer",
     "build_cmd": "./gradlew compileDebugKotlin",
     "test_cmd": "./gradlew test",
     "jit_rules": {
       "domain/": [".agents/rules/domain.md", "BUSINESS_RULES.md"],
       "presentation/": [".agents/rules/presentation.md"]
     },
     "worktree_base_branch": "develop"
   }
   ```
2. **Spec cerrada (`specs/no_sunday_classes.md`):**
   * **Alcance permitido:** `domain/usecases/ScheduleClassUseCase.kt` y `app/src/test/.../ScheduleClassUseCaseTest.kt`.
   * **PROHIBIDO:** `data/`, `presentation/`, `AGENTS.md`.
   * **Comandos de verificación:** `./gradlew testDebugUnitTest --tests "*ScheduleClassUseCaseTest"`.
3. **Ejecución en `ai-factory`:**
   * `FeatureOrchestrator` crea `../HomeTutorPro-wt-no-sunday-classes` desde `develop`.
   * `AgenticEngine` carga `AGENTS.md` (prefijo cacheado) + `.agents/rules/domain.md` + `BUSINESS_RULES.md` (JIT), ignorando reglas de Compose o Room.
   * Si el Builder intenta editar `HomeScreen.kt`, `system_tools.py` lo frena al instante: `SCOPE VIOLATION`.
   * El Builder edita el UseCase + test con `patch_file` y ejecuta `./gradlew testDebugUnitTest`.
4. **Blind Review:**
   * `BlindReviewer` (en modelo `pro`, sin historial del Builder) verifica Scope, ejecuta el comando de test de la spec y lee el `git diff`. Devuelve `VERDICT: PASS`.
5. **Salida FinOps (`HomeTutorPro/.agents/.telemetry/runs.jsonl`):**
   ```text
   📊 FinOps [HomeTutorPro | approved] | iters=5 | tools=7 | tokens=11400in/980out (cache 72.0%) | ~$0.0009 | 14.2s
   ```

---

## 4. Qué vive dónde y cómo se usa en tu máquina

| Repositorio | Ruta | Qué contiene |
| :--- | :--- | :--- |
| **Motor compartido** | `/Users/susanacordobaserrano/ai-factory` | CLI (`ai-factory`), `ProjectConfig`, `AgenticEngine`, `BlindReviewer`, `FeatureOrchestrator`, `ModelRouter`, `RunLedger`, `EvalHarness`, `mcp_server`. |
| **App Android** | `/Users/susanacordobaserrano/AndroidStudioProjects/HomeTutorPro` | `AGENTS.md`, `BUSINESS_RULES.md`, `.agents/rules/`, `.agents/factory.json`, `specs/`, `agents_dev/` (laboratorio original). |
| **Portfolio Web** | `/Users/susanacordobaserrano/devsusana-portfolio` | `AGENTS.md`, `.agents/rules/`, `.agents/factory.json`, `specs/`, `agents_web/`. |

### Comandos de `ai-factory`
Binario instalado: `/Users/susanacordobaserrano/ai-factory/.venv/bin/ai-factory`

```bash
# Inicializar contrato .agents/factory.json en un repo nuevo
ai-factory init --repo /ruta/al/repo --stack android   # o web | generic

# Ejecutar 1 spec en worktree aislado con ModelRouter + BlindReviewer + FinOps
ai-factory run --repo /ruta/al/repo --spec specs/mi_feature.md

# Descomponer 1 Blueprint en N specs disjuntas (y con --execute lanzar el Swarm)
ai-factory blueprint --repo /ruta/al/repo --blueprint specs/mi_blueprint.md [--execute --workers 2]

# Ejecutar varias specs disjuntas en paralelo (cada una en su git worktree)
ai-factory swarm --repo /ruta/al/repo --specs specs/a.md specs/b.md --workers 2

# Ver resumen FinOps acumulado de un proyecto
ai-factory ledger --repo /ruta/al/repo

# Validar las compuertas del arnés (0 costes de LLM por defecto, o --live contra modelo real)
ai-factory eval [--live --provider gemini]

# Arrancar servidor MCP por stdio (para clientes IDE)
ai-factory mcp
```

### ¿Cómo practicar sin gastar dinero?
1. **`ai-factory eval` y tests unitarios:** Cuestan **\$0** (usamocks deterministas para probar el arnés, el *Scope Guard*, el *Model Router* y el *Ledger*).
2. **En tu día a día:** Usa **Antigravity** (con tus `AGENTS.md` + `.agents/rules/` que ya están optimizados) sin gastar tu API Key externa.
3. **Pruebas puntuales reales:** Usa `gemini-3.1-flash-lite` con *specs* pequeñas y acotadas; una ejecución de 5–6 turnos suele costar fracciones de céntimo (`~$0.001`).

---

## 5. Preguntas típicas de entrevista técnica (y cómo responderlas)

* **¿Cuál es la diferencia entre Prompt Caching y Just-in-Time Context?**
  * *Caching* deja un bloque pequeño e inmutable al principio del prompt para abaratar llamadas repetidas. *JIT* inyecta al final solo las reglas relevantes de la capa afectada para reducir ruido y *Lost in the Middle*.
* **¿Por qué separar Builder y Blind Reviewer?**
  * Para eliminar el sesgo de confirmación del mismo historial de conversación. El revisor solo ve *spec*, `git diff` y salida real de tests/compilación.
* **¿Por qué `git worktree` en lugar de cambiar de rama?**
  * Porque permite paralelismo real en disco sin `git stash`, sin colisiones de compilación ni mezclar diffs de tareas distintas.
* **¿Qué diferencia hay entre Unit Tests y Evals en sistemas agénticos?**
  * Los unit tests verifican el código del producto; los evals miden la tasa de éxito, iteraciones y coste del propio arnés/agente frente a cambios de prompt o modelo.
* **¿Qué es AI FinOps?**
  * Medir y optimizar el *Coste por Spec Aprobada* combinando *Caching*, *JIT*, determinismo antes que LLM, *Model Routing* y *Evals*.
