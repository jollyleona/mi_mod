## Versión 0.8.25 — fijación individual de bloques

- Se elimina el botón general «Fijar bloques» del encabezado de la biblioteca.
- Cada fila del catálogo muestra su propia chincheta; al pulsarla, ese bloque se mueve al principio de la lista.
- Al volver a pulsar la chincheta, el bloque deja de estar fijado y recupera su posición normal.
- La fijación individual respeta los filtros de búsqueda y conserva el orden original dentro de los bloques fijados y no fijados.
- Se mantiene la presentación vertical y el diseño adaptable de la biblioteca.

## Versión 0.8.24 — lista de bloques fijable y diseño adaptable

- Se elimina el botón «Arriba» que movía la biblioteca completa.
- La biblioteca conserva su ubicación lateral/inferior o puede seguir flotando con el control existente.
- Se añade «Fijar bloques»: la lista de bloques de Minecraft pasa a la parte superior interna de la biblioteca, en formato horizontal con iconos. «Desfijar» la devuelve debajo de los controles.
- La distribución se recalcula usando el tamaño real disponible: ventanas estrechas pasan a una disposición compacta y ventanas amplias vuelven a la distribución lateral.
- Se ajustan dinámicamente el ancho/alto del panel, el espacio del visor 3D, la lista de bloques y los controles para evitar tamaños mínimos rígidos en pantallas pequeñas.

## Versión 0.8.23 — biblioteca anclable arriba y simetría sin dobles pasadas

- La biblioteca de bloques ahora puede anclarse arriba o a la derecha, además de mantenerse como panel flotante.
- En la posición superior, el catálogo se convierte en una franja horizontal compacta y muestra flechas para seleccionar el bloque anterior o siguiente; también se conservan las flechas del teclado.
- Durante una pasada de colocación o borrado, cada pareja de posiciones reflejadas se procesa una sola vez, incluso al atravesar el plano de simetría.
- La colocación masiva evita volver a aplicar el pincel sobre las posiciones reflejadas que ya se procesaron.
- Se añaden pruebas para el anclaje superior y para el centro de espejo en 0.5: colocar o borrar una pareja no altera las celdas vecinas.

## Versión 0.8.22 — barra superior simplificada y controles en los bordes

- El botón de anclaje/desanclaje de la biblioteca ahora está dentro del propio encabezado de Bloques. Anclada, la biblioteca permanece a la derecha.
- Se eliminan los botones de arrastre y de cambio de tamaño: las ventanas usan sus bordes nativos y la biblioteca flotante se mueve/redimensiona desde sus bordes.
- Deshacer y Rehacer pasan a ser botones de icono (↶ y ↷).
- Se elimina el botón superior «Bloques» y el botón «Desanclar ventanas».
- «Editar interfaces» se simplifica a «Editar» y activa/desactiva el redimensionado desde los bordes.
- Se corrige el identificador de versión de la aplicación a 0.8.22.

## Versión 0.8.21 — interfaces ajustables y selección optimizada

- Se recuperan los botones Deshacer y Rehacer en la barra superior.
- Se añade un control superior para activar o desactivar el redimensionado de interfaces; los paneles principales se pueden estirar o encoger con sus tiradores.
- La biblioteca de bloques puede desanclarse, moverse arrastrando su título y volver a anclarse a la derecha.
- El catálogo permanece accesible desde la parte superior y las flechas arriba/abajo recorren los bloques visibles y cambian el bloque activo.
- Se elimina el texto introductorio «Activa una capa...» de la ventana de capas.
- La selección múltiple deja de recorrer todos los bloques y crear doce nodos por bloque seleccionado en cada actualización: ahora dibuja los contornos en una única malla dinámica.
- Los planos de espejo se hacen algo más transparentes y los desplazamientos X/Y/Z siguen siendo independientes.

## Versión 0.8.20 — espejos independientes y mayor transparencia

- Cada plano de espejo se mueve únicamente a lo largo de su propio eje; ajustar X no desplaza los planos Y/Z, y viceversa.
- La posición visual de cada plano se centra en los otros ejes respecto a la base, pero su coordenada de reflexión es independiente.
- La interfaz aclara que las coordenadas del espejo son coordenadas mundiales; 0 es el origen global, no el centro ni el borde de la base.
- La opacidad visual de los planos baja del 20 % al 12 % para que la cuadrícula y la construcción se vean mejor a través de ellos.
- Al redimensionar la base, los planos se recolocan para conservar el centro visual de la base.
- Se añaden pruebas automáticas para verificar el movimiento independiente de X/Y/Z y la nueva transparencia.

## Versión 0.8.19 — controles verticales y centro exacto de espejos

- Los botones «+» y «−» de cada eje se muestran apilados verticalmente, con «+» encima de «−».
- Nuevo botón «Centrar» para situar los planos X y Z en el centro geométrico exacto de la base.
- En bases con dimensiones impares, el centro puede quedar en medio bloque (por ejemplo, coordenada 7,5); los reflejos siguen calculando posiciones enteras de bloque.
- Se amplía la zona de controles para que los botones apilados no se recorten en escritorio ni en móviles.
- Las pruebas automáticas verifican la disposición vertical y el reflejo en una base de 5 × 7 bloques.

## Versión 0.8.18 — cierre de la ventana de plantillas

- Se conecta la señal `close_requested` de la ventana «Plantillas de habitaciones» para que el botón X cierre la ventana correctamente.
- Se añade una prueba automática que abre el gestor, simula la pulsación de la X y comprueba que la ventana se libera.

## Versión 0.8.17 — borrado con simetría

- La herramienta Borrar elimina el bloque señalado y todas sus copias calculadas por los ejes de espejo activos.
- Supr y Backspace aplican el mismo borrado simétrico.
- El borrado sigue formando parte de una sola acción del historial, por lo que Ctrl+Z restaura todas las piezas eliminadas.
- Se añade una prueba automática para comprobar el borrado del original y su reflejo en el eje X.

## Versión 0.8.16 — colocación masiva vertical configurable

- La herramienta Masa ya no confirma la construcción al soltar el ratón: abre una configuración previa con vista 3D.
- Se puede ajustar la altura de 1 a 128 bloques y elegir entre paredes perimetrales, relleno sólido, suelo o techo.
- La previsualización muestra la geometría del modo seleccionado antes de confirmar; cancelar no modifica la habitación.
- La construcción vertical respeta el pincel, los ejes de simetría y el historial de deshacer como una única acción.
- Se añaden pruebas automáticas para paredes de varias alturas y su deshacer.

## Versión 0.8.14 — colocación masiva con pincel

- Nueva herramienta Colocación masiva, disponible en la barra y con atajo M.
- Arrastrar sobre la zona de construcción define un rectángulo en el plano horizontal; al soltar se rellena con el bloque activo o con el pincel aplicado.
- Cada celda ejecuta el pincel de forma independiente y respeta los pesos de sus materiales y los ejes de simetría activos.
- Se muestra una previsualización del área antes de soltar.
- La operación se registra como una sola acción de deshacer.

## Versión 0.8.13 — materiales independientes en pincel simétrico

- El pincel realiza una selección de material independiente para cada posición generada por la simetría.
- Cuando hay varios materiales habilitados, evita repetir el material de la posición reflejada inmediatamente anterior siempre que exista otra opción válida.
- Se respetan los pesos/probabilidades configurados en el pincel entre las alternativas disponibles.
- Los pinceles de un solo material mantienen el comportamiento anterior.

## Versión 0.8.12 — espacio de trabajo compacto en Windows

- La barra inferior del editor de Windows se reduce de 176 a 112 px para ampliar el visor 3D.
- La biblioteca lateral de Windows se estrecha de 370 a 300 px y reduce el tamaño de la tarjeta del bloque activo.
- Se compactan los espacios entre controles y se reserva más altura para el visor y la lista de bloques.
- Android conserva su distribución móvil independiente.

## Versión 0.8.11 — biblioteca visual y escala de Windows

- Se elimina el panel azul informativo de la biblioteca para dar más espacio a los proyectos.
- La biblioteca ofrece vista de lista y vista de cuadrícula con previsualizaciones 3D generadas a partir de los bloques guardados en cada proyecto.
- Se añaden criterios de ordenación por modificación reciente, nombre ascendente/descendente, antigüedad y cantidad de bloques.
- La vista y el criterio de ordenación se guardan en la biblioteca y se conservan al reiniciar.
- La interfaz de Windows usa una escala compacta independiente de Android y una ventana inicial de escritorio más contenida.
- Se mantienen la creación, apertura, edición, duplicado, eliminación, búsqueda, grupos, etiquetas y favoritos.

## Versión 0.8.10 — desplazamiento independiente de los planos de espejo

- Cada eje X, Y y Z mantiene su interruptor independiente y permite activar varios ejes simultáneamente.
- Al activar un eje aparecen junto a él los botones − y + para desplazar únicamente el plano de simetría de ese eje; al desactivarlo, los controles se ocultan.
- Los desplazamientos actualizan la posición del plano en el visor y el centro usado para reflejar bloques y aplicar plantillas.
- Se conserva la generación de todas las combinaciones de reflejo cuando hay varios ejes activos.

## Versión 0.8.9 — interruptores de espejo independientes

- La previsualización emergente crea la cámara dentro de la escena 3D antes de orientarla, ajusta el encuadre a los bloques y muestra la geometría real de la plantilla, incluidas las losas.
- El espejo se controla con tres interruptores independientes: X, Y y Z. Cada uno se activa o desactiva al pulsarlo y se pueden combinar varios ejes.
- Al activar varios ejes, se generan todas las combinaciones de reflejo correspondientes y se muestran los planos activos.
- El catálogo, los detalles y el selector de materiales muestran el nombre legible del bloque, sin exponer la ID. La ID sigue siendo la clave interna que se guarda en los archivos y exportaciones.

## Versión 0.8.6 — previsualización de plantillas y controles de espejo

- Al seleccionar una plantilla se abre una ventana emergente con una previsualización 3D de su estructura, dimensiones y número de bloques; verla no la aplica.
- Se elimina el botón para cambiar coordenadas del espejo; permanecen los tres controles X, Y y Z con sus ajustes +/−.

## Versión 0.8.5 — controles de espejo, arrastre de herramientas y pinceles

- Las flechas de los campos numéricos ya no seleccionan automáticamente el texto del valor al pulsarlas.
- El espejo muestra tres controles independientes X, Y y Z; cada uno despliega botones + y − apilados para ajustar su coordenada. Al elegir el punto en el visor se actualizan las tres coordenadas.
- Se elimina el acceso a Plantillas del pie de pantalla; permanece únicamente en el encabezado.
- La fila de herramientas (Seleccionar, Colocar, Eliminar, Sustituir, Puerta, Girar y Pincel) se puede desplazar arrastrando directamente sobre sus botones, sin depender de una barra deslizante.
- En Pinceles, la lista de materiales encontrados aparece como desplegable únicamente mientras se escribe una búsqueda; al borrar la búsqueda desaparece.
- Se muestra una sección delimitada con los materiales que forman el pincel y se elimina el botón Cerrar.

## Versión 0.8.4 — controles accesibles, espejo por coordenada y bloques de Mi Mod

- Se amplían los botones y los controles numéricos para facilitar la pulsación y evitar que el foco caiga accidentalmente en los campos de texto.
- El espejo se configura seleccionando directamente una coordenada sobre el visor; desaparecen los selectores de número de lados y los campos manuales del centro.
- Se recupera el acceso a Plantillas tanto en el encabezado como en la zona inferior del editor.
- Se refuerzan los bordes de los paneles y se añade un control visible para redimensionar las ventanas de pinceles y plantillas; sus botones permiten también arrastrarlas.
- El editor de pinceles elimina el texto introductorio y muestra una lista de resultados bajo la búsqueda, ordenada por coincidencia y actualizada con una breve pausa al escribir.
- Los botones del editor de pinceles se reorganizan según el ancho de la ventana.
- Se añade «Mena Tier I» en una categoría independiente «Mi Mod», con el identificador de bloque `mi_mod:mine_ore_marker`, sin mezclarlo con el catálogo vanilla.

## Versión 0.8.3 — controles contextuales y herramientas móviles

- Se eliminan los controles de entrada, ancho y alto: las puertas se siguen marcando sobre bloques existentes y ya no dependen de una orientación o tamaño configurado.
- Los controles de losas solo aparecen al seleccionar una losa; las escaleras muestran orientación (N/E/S/O) y mitad inferior/superior.
- Nuevo menú «Archivo» que agrupa Nuevo, Abrir, Guardar, Importar NBT y Exportar NBT.
- Se retira el botón Texturas y se eliminan Plantillas y Capas de la barra inferior; Capas permanece en la zona superior.
- Reflejar X/Z pasa a una zona contextual que solo aparece con bloques seleccionados.
- El editor de pinceles se adapta al tamaño disponible en móvil e incluye un botón Cerrar.
- La base permite alternar entre dimensiones vinculadas (cuadrada) y dimensiones independientes (rectangular).

## Versión 0.8.2 — interfaz limpia y opciones directas

- Se eliminan del encabezado el nombre de la aplicación, la versión y los textos de Minecraft Java; permanecen las acciones necesarias.
- Se elimina la etiqueta secundaria de versión de Minecraft de la biblioteca de bloques.
- Las opciones básicas de espejo, eje, orientación de entrada y losa pasan a botones de selección directa, sin desplegables.
- Se mantienen los ajustes avanzados de espejo y las dimensiones configurables.

## Versión 0.8.1 — diseños móviles vertical y horizontal

- Se separan las distribuciones móviles: en vertical, visor y biblioteca apilados; en horizontal, visor principal y biblioteca lateral con ancho calculado según el teléfono.
- El visor 3D se adapta al tamaño real de su contenedor mediante SubViewportContainer.stretch; se elimina el tamaño mínimo artificial que podía sobresalir y recortarse en móviles estrechos.
- La resolución del SubViewport se sincroniza con las dimensiones disponibles tras cada cambio de orientación o tamaño.
- Se actualizan las pruebas automatizadas para comprobar la biblioteca lateral adaptable y el ajuste exacto del visor en ambas orientaciones.

# Mi Mod — Dungeon Creator

## Versión 0.8.15 — alineación exacta de cuadrículas impares

- Las bases de ancho o largo impar se alinean a límites de bloque enteros; se elimina el desplazamiento de medio bloque entre la cuadrícula visible y las coordenadas de colocación.
- El suelo, la colisión, los límites de construcción y la malla de cuadrícula comparten el mismo origen calculado.
- La colocación normal, la simetría y la colocación masiva conservan posiciones de celda coherentes en bases pares e impares.
- Se añaden pruebas automáticas para bases de 5 × 7 bloques y selección de celdas.

## Versión 0.7.0 — Android y página de proyectos

- Nueva pantalla principal con tarjetas para abrir Dungeon Creator y acceder al repositorio de Mi Mod.
- Navegación de regreso a la página principal desde el editor.
- Diseño adaptable a móviles Android en orientación horizontal, con catálogo reorganizado debajo del visor y controles táctiles de cámara.
- Renderizado del visor a resolución reducida en dispositivos móviles y sombras desactivadas en móviles para reducir carga gráfica.
- Límite de 60 FPS y actualización del SubViewport solo cuando está visible.
- Exportación APK Android ARM64, además de Windows.


## Versión 0.6.9 (Android)

- Se incorpora exportación Android en APK para dispositivos ARM64.
- Orientación horizontal para aprovechar el editor 3D.
- Se activa la emulación de ratón desde la pantalla táctil para permitir interacción básica con los controles existentes.
- La compilación Android se valida y publica como artefacto de GitHub Actions.


Editor independiente de habitaciones 3D para Mi Mod.

## Versión 0.6.8

- Godot 4.7.2 estable.
- Base de Minecraft Java Edition 1.21.1 (DataVersion 3955).
- Catálogo vanilla con 1.060 registros de bloques e identificadores minecraft:...
- Mapa de texturas de los 1.060 bloques.
- Lee las texturas originales desde los assets de una instalación local de Minecraft; no redistribuye los PNG del juego.
- Formato propio de habitación .mroom y exportación de estructuras de Minecraft Java .nbt en GZIP.

## Novedades de 0.6.8

- La construcción queda limitada a los bordes de la base: no se pueden colocar bloques fuera de ella, tampoco mediante pintado, duplicado, extensión, simetría, ruta rápida o carga de habitaciones.
- Las pruebas verifican los cuatro bordes y permiten construir hasta la última celda interior.

## Novedades de 0.6.7

- El control modifica el tamaño de la base cuadrada (8–128 bloques), no las subdivisiones de la cuadrícula.
- La base visual, la colisión y la cuadrícula se redimensionan juntas desde un centro fijo; cada cuadrado conserva siempre 1×1 bloque.

## Novedades de 0.6.6

- Se pueden eliminar los pinceles guardados desde el selector; el cambio se conserva en brush_presets.json.
- Se pueden eliminar los pinceles guardados desde el selector; el cambio se conserva en brush_presets.json.
- Las puertas se muestran con una capa verde translúcida, en lugar de un color opaco. La marca cubre también los huecos de aire dentro del área seleccionada.

## Novedades de 0.6.5

- El editor de pinceles incluye un buscador de materiales por nombre, identificador y categoría; permite añadir directamente el resultado.
- El estiramiento crea la estructura fila por fila y reutiliza un índice de celdas ocupadas para evitar búsquedas repetidas.
- Al arrastrar el gizmo de estiramiento solo se elimina y regenera la previsualización temporal, sin reconstruir el resto de la habitación.

## Novedades de 0.6.3

- La selección de bloques muestra un reborde amarillo brillante alrededor de cada bloque seleccionado.
- La herramienta Puerta ya no construye un marco ni coloca aire: arrastrar sobre bloques existentes los marca como parte de una puerta, sin alterar la habitación.
- Los bloques marcados quedan resaltados en verde y se conservan en .mroom y en los metadatos NBT de Mi Mod.
- Catálogo de bloques más ancho, visible y con una tarjeta de previsualización grande del bloque activo, búsqueda e iconos mayores.

- Arrastrar en el visor coloca, sustituye o elimina varios bloques en una pasada.
- Supr elimina inmediatamente el bloque situado bajo el cursor.
- Ctrl+Z deshace y Ctrl+Y rehace operaciones, incluidas las entradas.
- La selección se puede desplazar por X, Y y Z.
- Repetición del patrón en X, Y y Z para construir filas, paredes y volúmenes repetidos.
- Puertas marcadas arrastrando sobre bloques ya colocados: no se crean ni eliminan bloques; la selección se guarda como metadato de puerta.
- Indicador inferior del bloque activo y del bloque bajo el cursor.
- Se elimina el panel lateral izquierdo y el visor 3D ocupa ese espacio.
- Copiar, pegar y clonar quedan como atajos y ya no ocupan botones inferiores.

## Apariencia de los bloques

El editor carga los recursos de bloque incluidos en la compilación. No hay un botón independiente de «Texturas» ni se necesita configurar una carpeta desde la interfaz. Si una textura no está disponible, se conserva la previsualización alternativa del catálogo.

Nota: la previsualización 3D aplica una textura común a las caras del cubo; los modelos especiales y las texturas diferentes por cara pueden verse simplificados respecto al juego.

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
| Marcar puerta | G y arrastrar sobre bloques ya colocados |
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
- Las puertas son marcas sobre bloques existentes y se guardan como metadatos para que Mi Mod pueda interpretarlas; no se genera automáticamente una abertura.
- No se redistribuyen texturas del juego; hace falta una instalación local de Minecraft para usar los archivos originales.
- La exportación Android queda aplazada hasta estabilizar la versión de PC.

## Probar

1. Descarga MiModDungeonCreator-0.6.5-Windows.zip desde los artefactos de GitHub Actions.
2. Descomprime y ejecuta MiModDungeonCreator-0.6.5.exe.
3. Construye una habitación, guarda un .mroom y exporta un .nbt.
4. Usa el .mroom para seguir editando y el .nbt para importar la estructura en Minecraft.

Godot 4.7.2 también permite abrir directamente este proyecto con project.godot.
