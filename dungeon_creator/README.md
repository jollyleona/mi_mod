# Mi Mod — Dungeon Creator

Editor independiente de habitaciones 3D para Mi Mod.

## Versión 0.6.1

- Godot 4.7.2 estable.
- Base de Minecraft Java Edition 1.21.1 (DataVersion 3955).
- Catálogo vanilla con 1.060 registros de bloques e identificadores minecraft:...
- Mapa de texturas de los 1.060 bloques.
- Lee las texturas originales desde los assets de una instalación local de Minecraft; no redistribuye los PNG del juego.
- Formato propio de habitación .mroom y exportación de estructuras de Minecraft Java .nbt en GZIP.

## Novedades de 0.6.1

- Arrastrar en el visor coloca, sustituye o elimina varios bloques en una pasada.
- Supr elimina inmediatamente el bloque situado bajo el cursor.
- Ctrl+Z deshace y Ctrl+Y rehace operaciones, incluidas las entradas.
- La selección se puede desplazar por X, Y y Z.
- Repetición del patrón en X, Y y Z para construir filas, paredes y volúmenes repetidos.
- Puertas creadas arrastrando sobre una pared: el editor coloca el marco y guarda aire explícito en el hueco.
- Indicador inferior del bloque activo y del bloque bajo el cursor.
- Se elimina el panel lateral izquierdo y el visor 3D ocupa ese espacio.
- Copiar, pegar y clonar quedan como atajos y ya no ocupan botones inferiores.

## Texturas de Minecraft

El creador busca la carpeta de assets de Minecraft en la ubicación habitual de Windows. Si no la detecta, pulsa el botón Texturas y selecciona manualmente la carpeta assets de .minecraft. El programa utiliza el índice de recursos instalado y la caché local de objetos para localizar las imágenes. El catálogo y el visor usan filtrado nearest-neighbour para conservar el estilo pixel art.

Para respetar los archivos originales del juego, el repositorio contiene el mapa de nombres de bloque a textura, pero no incluye copias de las imágenes oficiales. Si no hay una instalación local disponible, el editor conserva iconos de color de reserva.

Nota: esta versión aplica una misma textura cuadrada a las caras visibles del cubo de previsualización. Los modelos de geometría especial y los bloques con texturas distintas por cara todavía pueden verse simplificados respecto al juego.

## Versiones anteriores

### 0.1.0 — Editor 3D básico
- Proyecto Godot independiente, zona 3D y catálogo a la derecha.
- Cuadrícula de 1×1, cámara orbital y controles de ratón.
- Colocar, seleccionar y eliminar bloques.

### 0.2.0 — Catálogo vanilla
- 1.060 registros del catálogo para Minecraft Java 1.21.1.
- Identificadores, propiedades, estados y rangos de estados.
- Búsqueda por nombre, identificador y categoría.
- Solo bloques, no objetos.

### 0.3.0 — Edición de bloques
- Selección múltiple con Ctrl o Shift + clic.
- Sustituir bloque seleccionado por el bloque del catálogo.
- Copiar, pegar y clonar selecciones mediante atajos.

### 0.4.0 — Transformaciones y simetría
- Rotar selección 90 grados y reflejar en X o Z.
- Simetría al colocar: 2, 4 y 8 lados.
- Centro de simetría ajustable y transformación de propiedades direccionales comunes.

### 0.5.0 — Habitaciones y entradas
- Guardar y abrir archivos .mroom en JSON.
- Guardar identificadores, propiedades, posiciones y dimensiones.
- Entradas con lado, ancho y alto.
- Losas inferiores y superiores en medios bloques del eje Y.

### 0.6.0 — Exportación NBT
- Estructuras Minecraft Java 1.21.1, GZIP, palette, posiciones y DataVersion 3955.
- Metadatos mi_mod.doors para que el mod pueda recuperar entradas.

## Controles de PC

| Acción | Control |
|---|---|
| Seleccionar | V |
| Colocar bloques | B o arrastrar con botón izquierdo |
| Eliminar con herramienta | X o arrastrar |
| Eliminar bajo cursor | Supr |
| Sustituir | T o arrastrar |
| Crear puerta | G y arrastrar de una esquina a la otra |
| Copiar selección | Ctrl + C |
| Pegar selección | Ctrl + V |
| Clonar selección | Ctrl + D |
| Deshacer | Ctrl + Z |
| Rehacer | Ctrl + Y |
| Girar 90° | R |
| Reflejar X | H |
| Reflejar Z | J |
| Cancelar selección | Esc |
| Orbitar cámara | Botón derecho + arrastrar |
| Desplazar cámara | Botón central + arrastrar |
| Zoom | Rueda del ratón |

Ctrl o Shift + clic permite añadir bloques a la selección. Los campos inferiores permiten desplazar la selección y repetir el mismo patrón en los tres ejes. El eje Y mantiene la precisión de medio bloque para las losas.

## Archivos

- .mroom: formato editable, con bloques, propiedades y entradas.
- .nbt: estructura de Minecraft Java; guarda los bloques y la paleta. Los metadatos de puertas se escriben también en el compuesto extra mi_mod.

## Limitaciones conocidas

- La previsualización utiliza un cubo con una textura común en todas sus caras; no es todavía un render completo de modelos y estados de Minecraft.
- Los bloques con entidades de bloque (por ejemplo, cofres con inventarios, carteles con texto o spawners configurados) se exportan como el bloque básico; sus datos internos no se editan ni conservan todavía.
- Las propiedades direccionales se transforman en casos comunes, pero no se ha implementado el ajuste manual de todas las propiedades.
- Las entradas se guardan como bloques reales de marco y aire más metadatos. Minecraft vanilla no las convierte automáticamente en una entrada de mazmorra del mod.
- No se redistribuyen texturas del juego; hace falta una instalación local de Minecraft para usar los archivos originales.
- La exportación Android queda aplazada hasta estabilizar la versión de PC.

## Probar

1. Descarga MiModDungeonCreator-0.6.1-Windows.zip desde los artefactos de GitHub Actions.
2. Descomprime y ejecuta MiModDungeonCreator-0.6.1.exe.
3. Construye una habitación, guarda un .mroom y exporta un .nbt.
4. Usa el .mroom para seguir editando y el .nbt para importar la estructura en Minecraft.

Godot 4.7.2 también permite abrir directamente este proyecto con project.godot.
