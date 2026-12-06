# Guía Maestra: Tu AI Factory (De Cero a Experta)

> Documentación completa de referencia sobre qué hace tu **AI Factory** (`/Users/susanacordobaserrano/ai-factory`), cómo trabaja por dentro, qué necesita en cada proyecto, qué comandos usar y cuándo merece la pena aplicarla frente al trabajo interactivo en el IDE.

---

## 1. Visión general: ¿Qué es cada pieza?

Para no mezclar conceptos, distingue siempre estas **3 capas**:

| Pieza | Qué es | Dónde vive | Cuándo se usa |
| :--- | :--- | :--- | :--- |
| **Contrato del Proyecto** | Reglas y especificaciones (`AGENTS.md`, `.agents/rules/`, `BUSINESS_RULES.md`, `.agents/factory.json`, `specs/`) | Dentro de cada repo (`HomeTutorPro`, `devsusana-portfolio`, futuras apps) | **Siempre** (lo lee tanto Antigravity como `ai-factory`). |
| **Motor Autónomo (`ai-factory`)** | CLI y paquete Python desacoplado que ejecuta `worktree → Builder → BlindReviewer → PR` | `/Users/susanacordobaserrano/ai-factory` | Cuando quieres ejecutar *specs* cerradas en lote/background vía API Key o auditar métricas FinOps. |
| **IDE / ADE (Antigravity)** | Tu entorno interactivo principal con chat, subagentes y terminal | Tu IDE | Tu **día a día** para diseñar, explorar, refactorizar y desarrollar features paso a paso. |

---

## 2. Cómo trabaja `ai-factory` por dentro

```mermaid
flowchart LR
    Spec["specs/mi_feature.md"] --> Config["Lee .agents/factory.json"]
    Config --> WT["Crea git worktree aislado"]
    WT --> Builder["Builder (ModelRouter: tier rápido)<br/>AGENTS.md cacheable + JIT rules + Scope Guard"]
    Builder --> Verify["Compila / Testea<br/>(build_cmd & test_cmd)"]
    Verify --> Blind["BlindReviewer (ModelRouter: tier pro)<br/>Contexto limpio sobre git diff"]
    Blind -- "FAIL" --> Builder
    Blind -- "PASS" --> Ledger["Guarda FinOps en .agents/.telemetry/runs.jsonl"]
    Ledger --> PR["Aprobación / GitHub PR"]
```

### Los 6 mecanismos clave que incorpora tu fábrica
1. **Prefijo cacheable + *Just-in-Time (JIT) Context*:**
   * `AGENTS.md` raíz es corto y estable (~50 líneas) para que los proveedores cacheen el inicio del `system_prompt` (descuento de 75–90% en tokens de entrada).
   * `.agents/rules/*.md` se inyectan **solo cuando la *spec* toca esa capa** (según el mapa `jit_rules` de `.agents/factory.json`), evitando ruido (*Lost in the Middle*).
2. **Bloqueo de *Scope* en tiempo de escritura:**
   * `system_tools.py` lee `## 2. Alcance (Scope)` de la *spec* y rechaza al instante (`SCOPE VIOLATION`) cualquier `patch_file` o `write_new_file` fuera de los archivos permitidos.
3. **Blind Reviewer (Verificación sin sesgo):**
   * Se lanza en un contexto limpio, sin herramientas de edición y sin el historial del Builder. Solo recibe la *spec*, el `git diff` real y la salida de los comandos de verificación.
4. **Model Routing (FinOps por rol):**
   * `ModelRouter` asigna por defecto un modelo rápido/económico al **Builder** (`gemini-3.1-flash-lite`) y uno más potente al **BlindReviewer** (`gemini-2.5-pro`).
5. **Observabilidad y FinOps (`RunLedger`):**
   * Cada ejecución registra `input_tokens`, `output_tokens`, `cached_tokens`, *Cache Hit Rate*, coste estimado en USD, iteraciones, duración y resultado en `<repo>/.agents/.telemetry/runs.jsonl`.
   * Guía detallada: [`FINOPS_Y_OBSERVABILIDAD_IA.md`](./FINOPS_Y_OBSERVABILIDAD_IA.md).
6. **Evals deterministas:**
   * `eval_harness.py` valida que las compuertas del `BlindReviewer` (bloqueo de *Scope*, fallos de build, diff vacío) funcionen al 100% ante cualquier cambio en la fábrica.

---

## 3. Qué necesita para funcionar

### Requisitos en tu máquina
* **Entorno Python de la fábrica:** `/Users/susanacordobaserrano/ai-factory/.venv` (con `ai-factory` instalado en modo editable).
* **API Key** (solo necesaria para `ai-factory run` con llamadas reales a LLM):
  ```bash
  export GEMINI_API_KEY="tu-api-key"
  # Opcional si usas Claude:
  export ANTHROPIC_API_KEY="tu-api-key"
  # Opcional para sobreescribir modelos por rol:
  export AI_FACTORY_BUILDER_MODEL="gemini-3.1-flash-lite"
  export AI_FACTORY_REVIEWER_MODEL="gemini-2.5-pro"
  ```

### Requisitos dentro de cada proyecto destino
1. `AGENTS.md` raíz compacto.
2. `.agents/rules/*.md` (reglas modulares por capa/tecnología).
3. `.agents/factory.json` con la persona, comandos de build/test y mapa `jit_rules`.

---

## 4. Comandos a usar: dónde y cuándo

Ejecuta los comandos usando el binario del entorno de `ai-factory` (o añádelo a tu `PATH`):

```bash
ALIAS_FACTORY="/Users/susanacordobaserrano/ai-factory/.venv/bin/ai-factory"
```

| Comando | Qué hace | Cuándo usarlo |
| :--- | :--- | :--- |
| `ai-factory init --repo <ruta> --stack android\|web\|generic` | Crea `.agents/factory.json` base | Una sola vez al dar de alta un proyecto nuevo (o un nuevo gremio marca blanca). |
| `ai-factory run --repo <ruta> --spec specs/x.md` | Crea `worktree`, ejecuta Builder + BlindReviewer y registra FinOps | Cuando tienes una *spec* cerrada y quieres que el agente trabaje aislado de principio a fin. |
| `... --no-worktree --auto --pr` | Flags opcionales de `run` | `--no-worktree`: trabaja en la rama actual. `--auto`: sin preguntas interactivas. `--pr`: abre PR con `gh`. |
| `ai-factory ledger --repo <ruta>` | Muestra resumen de ejecuciones, tasa de aprobación, tokens y coste | Para revisar tus métricas FinOps de un proyecto. |
| `ai-factory eval` | Corre la suite de evaluación determinista de `ai-factory` | Después de modificar reglas o lógica de `ai-factory` para asegurar 0 regresiones. |
| `ai-factory mcp` | Arranca el servidor MCP por `stdio` (`factory_get_config`, `factory_select_jit_rules`, `factory_check_scope`, `factory_ledger_summary`) | Solo si quieres conectar `ai-factory` como servidor MCP en un cliente IDE. |

---

## 5. Git Worktrees: qué son, comandos y cuándo usarlos

Un **git worktree** permite tener **varias ramas abiertas en carpetas físicas distintas al mismo tiempo**, compartiendo un único historial `.git` (sin clonar el repo ni hacer `git stash`).

### ¿Cuándo compensa usarlos?
* **Urgencia en medio de una feature:** Tienes cambios a medias en `HomeTutorPro/` y necesitas arreglar un bug en `main`/`develop` sin tocar tu carpeta ni perder el estado de Android Studio.
* **Paralelismo:** Un agente trabaja en `HomeTutorPro-wt-feat-a` mientras tú sigues en `HomeTutorPro/`.

### Comandos manuales rápidos
```bash
# Crear un worktree nuevo con rama propia desde develop
git worktree add -b fix/urgente ../HomeTutorPro-wt-urgente develop

# Listar worktrees activos
git worktree list

# Borrar el worktree cuando ya hayas mergeado la rama
git worktree remove ../HomeTutorPro-wt-urgente
```

---

## 6. Regla práctica: ¿Cuándo usar Antigravity vs. `ai-factory`?

* **Usa Antigravity (sin `ai-factory` CLI):** En tu desarrollo diario interactivo, diseño de arquitectura, debugging difícil o pantallas nuevas donde quieres dialogar e iterar rápido.
* **Usa `ai-factory` (o `CI/CD`):** Para tareas repetitivas/en lote con *specs* muy cerradas, ejecuciones headless, experimentos FinOps/Evals o futuras variantes **marca blanca**.
