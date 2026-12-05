# Mi Mod — Dungeon Creator

Editor independiente de habitaciones 3D para Mi Mod.

## Versión 0.6.0

- Godot 4.7.2 estable.
- Base de Minecraft Java Edition 1.21.1 (DataVersion 3955).
- Catálogo vanilla con 1.060 registros de bloques e identificadores minecraft:...
- Formato propio de habitación .mroom.
- Exportación de estructuras de Minecraft Java .nbt comprimidas en GZIP.

## Versiones incluidas

### 0.1.0 — Editor 3D básico
- Proyecto Godot independiente, zona central 3D, panel izquierdo vacío y catálogo a la derecha.
- Cuadrícula de 1×1, cámara orbital y controles de ratón.
- Colocar, seleccionar y eliminar bloques.

### 0.2.0 — Catálogo vanilla
- 1.060 registros del catálogo de bloques para Minecraft Java 1.21.1.
- Identificadores, propiedades, estados y rangos de estados.
- Búsqueda por nombre, identificador y categoría.
- No se añaden objetos que no sean bloques.

### 0.3.0 — Edición de bloques
- Selección múltiple con Ctrl o Shift + clic.
- Sustituir bloque seleccionado por el bloque del catálogo.
- Copiar, pegar y clonar selecciones.
- Atajos para las herramientas principales.

### 0.4.0 — Transformaciones y simetría
- Rotar selección 90 grados.
- Reflejar selección en X o Z.
- Simetría al colocar: 2 lados, 4 lados y 8 lados.
- Centro de simetría ajustable en X y Z.
- Transformación básica de propiedades direccionales comunes.

### 0.5.0 — Habitaciones y entradas
- Guardar y abrir archivos .mroom en JSON.
- Guardar identificadores, propiedades, posiciones y dimensiones.
- Crear entradas con lado, ancho y alto.
- Entradas visibles en el editor como marcos de referencia.
- Las losas inferiores y superiores se guardan en medios bloques del eje Y.

### 0.6.0 — Exportación NBT
- Exporta estructuras compatibles con el formato de estructura de Minecraft Java 1.21.1.
- NBT comprimido con GZIP.
- Palette de estados, posiciones relativas y DataVersion 3955.
- Incluye metadatos mi_mod.doors adicionales para que el mod pueda recuperar las entradas.
- El archivo .mroom sigue conservando los metadatos completos y es el formato editable recomendado.

## Controles de PC

| Acción | Atajo |
|---|---|
| Seleccionar | V |
| Colocar | B |
| Eliminar | X |
| Sustituir | T |
| Crear entrada | G |
| Copiar selección | Ctrl + C |
| Pegar selección | Ctrl + V |
| Clonar selección | Ctrl + D |
| Girar 90° | R |
| Reflejar X | H |
| Reflejar Z | J |
| Cancelar selección | Esc |
| Orbitar cámara | Botón derecho + arrastrar |
| Desplazar cámara | Botón central + arrastrar |
| Zoom | Rueda del ratón |

Ctrl o Shift + clic permite añadir o quitar bloques de la selección.

## Archivos

- .mroom: archivo editable propio del creador, con posiciones, propiedades y entradas.
- .nbt: estructura de Minecraft Java; contiene bloques y paleta. Los metadatos de puertas se escriben también en el compuesto extra mi_mod.

## Limitaciones conocidas de 0.6.0

- Los cubos de vista previa usan colores aproximados, no las texturas/modelos originales del juego.
- Los bloques con entidades de bloque (por ejemplo, cofres con inventarios, carteles con texto o spawners configurados) se exportan como el bloque básico; sus datos internos no se editan ni conservan todavía.
- Las propiedades direccionales se transforman en los casos comunes, pero no se ha implementado el ajuste manual de todas las propiedades de los 1.060 bloques.
- Las entradas son metadatos del creador y del compuesto personalizado mi_mod; Minecraft vanilla no las convierte automáticamente en una entrada de mazmorra.
- La exportación Android queda aplazada hasta que se pruebe y estabilice la versión de PC.

## Probar

1. Descarga MiModDungeonCreator-0.6.0-Windows.zip desde los artefactos de GitHub Actions.
2. Descomprime y ejecuta MiModDungeonCreator-0.6.0.exe.
3. Construye una habitación, guarda un .mroom y exporta un .nbt.
4. Usa el .mroom para seguir editando y el .nbt para importar la estructura en Minecraft.

Godot 4.7.2 también permite abrir directamente este proyecto con project.godot.
