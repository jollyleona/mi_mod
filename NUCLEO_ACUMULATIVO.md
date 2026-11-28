# Mi Mod — núcleo de progresión acumulativa

## Cambios incluidos

- `ProgressionManager.effectiveLevel(int)` genera una copia efectiva del nivel sin modificar los datos originales de `levels.json`.
- Vida, daño y velocidad de monstruos conservan el mayor multiplicador alcanzado. Son valores finales: no se multiplican entre sí.
- La probabilidad de monstruos extra conserva el mayor valor alcanzado y se limita al intervalo 0–1.
- Los efectos se acumulan entre niveles; si un efecto aparece varias veces, se conserva su amplificador más alto.
- La vida máxima de los jugadores conserva el menor valor alcanzado.
- La regeneración natural permanece desactivada si un nivel alcanzado la desactiva.
- La dificultad del mundo conserva el nivel más alto alcanzado.
- Los desbloqueos `unlockedMechanics`, `unlockedCreatures` y `unlockedEvents` se acumulan y quedan disponibles para los sistemas futuros.
- Se añaden consultas `isMechanicUnlocked`, `isCreatureUnlocked` e `isEventUnlocked` para que las futuras mecánicas consulten esos desbloqueos.
- Al cambiar de nivel se recalculan también los atributos de los monstruos hostiles que ya están cargados. Los modificadores propios se reemplazan en vez de volver a apilarse.
- `/dificultad info` muestra los valores efectivos acumulados.

## Compatibilidad de configuración

Los `levels.json` anteriores siguen siendo válidos. Los tres nuevos campos son opcionales y, si no aparecen, se interpretan como listas vacías:

```json
{
  "unlockedMechanics": ["id_de_mecanica"],
  "unlockedCreatures": ["mi_mod:criatura"],
  "unlockedEvents": ["id_de_evento"]
}
```

Añade estos campos a cada objeto dentro de `levels` para definir qué se desbloquea en ese nivel. Los identificadores son etiquetas de configuración para los sistemas futuros; todavía no registran criaturas ni eventos por sí mismos.

## Compilación y verificación

El proyecto apunta a Minecraft 1.21.1 y compila el código para Java 21. El `BUILD.md` del proyecto indica que Fabric Loom 1.19.3 necesita ejecutar Gradle con Java 25. En el entorno de trabajo solo está disponible Java 21 y no se pudo descargar Gradle desde `services.gradle.org`, así que esta entrega todavía no está compilada ni probada dentro del juego.
