# Interfaz gráfica de configuración

## Abrir

En el cliente, pulsa **O** para abrir el editor de Mi Mod. La tecla se puede cambiar en Opciones → Controles → Mi Mod.

La pantalla tiene tres apartados:

- **Niveles:** modifica el nombre, descripción, día inicial, color, multiplicadores, probabilidad de monstruos extra, vida del jugador, regeneración y dificultad del mundo.
- **Desbloqueos:** asigna IDs separados por comas a `unlockedMechanics`, `unlockedCreatures` y `unlockedEvents`. Esos desbloqueos se acumulan desde el nivel indicado.
- **Mecánicas:** activa o desactiva los interruptores globales que ya existen en `general.json`.

## Permisos y servidor

Los cambios se envían como comandos al servidor. Por tanto, en multijugador solo puede modificarlos un operador con permiso de nivel 2. En un mundo individual, el jugador anfitrión puede usarlos.

La configuración se guarda en el mismo archivo `levels.json` o `general.json` que esté activo para ese servidor. Si el mundo tiene una copia propia dentro de `<carpeta del mundo>/mi_mod/`, se actualiza esa copia; de lo contrario se actualiza la configuración global.

## Uso de campos

- Los campos vacíos no se modifican.
- Para nombres y descripciones, sustituye los espacios por `_`.
- Las listas de IDs usan comas y no espacios; escribe `-` para vaciar una lista.
- Índice de nivel: empieza en 0 (el primer nivel es 0).

Esta es una primera versión funcional del editor. No descarga automáticamente los valores actuales del servidor a los campos; introduce solo los campos que quieras cambiar. La vista previa sincronizada y la gestión visual de crear/eliminar/reordenar niveles quedan para una iteración posterior.


## Pestaña Criaturas

La pestaña **Criaturas** edita `unlockedCreatures` del nivel seleccionado. IDs disponibles: `stalker`, `armored`, `infected` y `frenzied`. Los desbloqueos de niveles anteriores se mantienen activos.
