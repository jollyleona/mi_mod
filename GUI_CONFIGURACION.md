# Editor de configuración de dificultad

## Abrir el editor

En el juego, ejecuta `/dm stage settings` para editar la etapa actual o `/dm stage settings <índice>` para abrir otra. Necesitas permisos de administrador (nivel 2).

El editor tiene tres pestañas:

- **Etapa:** nombre, descripción, día inicial, color, dificultad, vida/daño/velocidad globales, vida del jugador y desbloqueos.
- **Mobs y apariciones:** multiplica atributos de todos los mobs o de uno o varios tipos concretos. Los IDs separados por comas forman un grupo.
- **Mob especial:** crea o actualiza una variante especial de uno o varios mobs existentes.

## Modificar mobs

En la pestaña **Mobs y apariciones**:

- Escribe `all` para cambiar los valores generales de todos los mobs.
- Escribe un ID como `minecraft:zombie` para modificar solo zombis.
- Escribe varios IDs separados por comas, por ejemplo `minecraft:zombie,minecraft:skeleton`, para aplicar los mismos valores al grupo.
- Las excepciones individuales tienen prioridad sobre los valores generales.

Los multiplicadores usan `1.0` como valor normal, `1.5` para un 50 % más y `2.0` para el doble.

## Bloquear apariciones naturales

En la misma pestaña, escribe IDs separados por comas en el campo de bloqueo, por ejemplo `minecraft:creeper,minecraft:phantom`.

Esto quita esos tipos de las listas de aparición natural de los biomas. **No elimina mobs que ya estén en el mundo.** Tampoco bloquea huevos, comandos o generadores. Hay que reiniciar el mundo/servidor para que los cambios en las listas de aparición se apliquen.

## Crear criaturas especiales

En **Mob especial**, indica un ID corto único, nombre visible, mobs base, probabilidad y multiplicadores. Habilidades disponibles:

- `none`: sin habilidad adicional.
- `infected_aura`: aura que afecta a jugadores cercanos.
- `low_health_rage`: gana velocidad cuando tiene poca vida.

Crear la variante la guarda en `config/mi_mod/special_creatures.json`. Después, vuelve a **Mobs y apariciones** y añade su ID a la lista de criaturas desbloqueadas de la etapa donde debe empezar a aparecer. Las criaturas especiales son variantes de mobs existentes; no añaden modelos ni entidades completamente nuevas.

## Guardado

Los cambios se envían al servidor y se guardan en la configuración activa. En multijugador, solo un operador puede guardar. Los desbloqueos de criaturas se acumulan desde la etapa elegida hacia las siguientes.
