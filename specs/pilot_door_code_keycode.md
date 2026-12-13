# SPEC: Soporte de "keycode" / "pin" en DoorCodeExtractor

- **Estado:** APPROVED
- **Rama / Worktree:** `feat/pilot-door-code-keycode`

## 1. Objetivo
Añadir soporte en `DoorCodeExtractor` para detectar códigos de acceso introducidos con las palabras clave `keycode` o `pin` (por ejemplo, `"Keycode: 4821"` o `"PIN: 1234#"`), manteniéndolo como cambio mínimo y seguro para validar el flujo de `ai-factory`.

## 2. Alcance (Scope) — Archivos permitidos
- **Modificar:**
  - `app/src/main/java/com/devsusana/hometutorpro/domain/utils/DoorCodeExtractor.kt`
  - `app/src/test/java/com/devsusana/hometutorpro/domain/utils/DoorCodeExtractorTest.kt`
- **PROHIBIDO modificar:**
  - `gradle/*`, `AGENTS.md`, `BUSINESS_RULES.md`
  - Ficheros fuera de la lista anterior sin aprobación previa.

## 3. Reglas de negocio aplicables
- Cumplir `BUSINESS_RULES.md` y `.agents/rules/domain.md` (sin imports de Android/AndroidX en `domain/`).
- Cumplir `.agents/rules/testing.md`.

## 4. Fuera de alcance (Out of Scope)
- No modificar UI, widgets ni repositorios.
- No cambiar el formato de salida de los patrones ya existentes (`Portero:`, `Timbre:`, `Código:`).

## 5. Criterios de aceptación (Verificables)
- [ ] **AC1:** Dado un texto con `"Keycode: 4821"`, cuando se llama a `DoorCodeExtractor.extractDoorCode`, entonces devuelve `"Keycode: 4821"`.
- [ ] **AC2:** Dado un texto con `"PIN: 1234#"`, cuando se llama a `DoorCodeExtractor.extractDoorCode`, entonces devuelve `"Pin: 1234#"` (o formato consistente con `formatResult`).
- [ ] **AC3:** Tests unitarios añadidos en `DoorCodeExtractorTest` y pasando para AC1 y AC2, sin romper los existentes.

## 6. Comandos de verificación obligatorios
```bash
./gradlew compileDebugKotlin
./gradlew testDebugUnitTest --tests "*DoorCodeExtractorTest*"
```
