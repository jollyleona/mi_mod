# Mi Mod — Dungeon Creator

Editor independiente de habitaciones 3D para Mi Mod.

## Versión actual: 0.2.0

- Motor: Godot 4.7.2 estable.
- Plataforma de juego: Minecraft Java Edition 1.21.1.
- Catálogo: 1.060 entradas de bloques vanilla con identificadores minecraft:...
- Por ahora se muestran bloques, no objetos que no sean bloques.

## Versiones

### 0.1.0 — Editor 3D básico
- Proyecto Godot independiente.
- Zona central de construcción 3D.
- Zona izquierda vacía y catálogo a la derecha.
- Cuadrícula de 1×1 y colocación alineada a bloques.
- Herramientas de seleccionar, colocar y eliminar.
- Cámara orbital con ratón, zoom y desplazamiento.
- Atajos de teclado: V seleccionar, B colocar, X eliminar.

### 0.2.0 — Catálogo vanilla de bloques
- Catálogo completo tomado del registro de bloques de Minecraft Java 1.21.1.
- Identificadores namespaced, por ejemplo minecraft:stone.
- Búsqueda por nombre, identificador y categoría.
- Propiedades/estados de bloque y rangos de estados incluidos en el catálogo para futuras versiones.
- No se incluyen objetos que no sean bloques.

## Probar en PC

1. Instala Godot 4.7.2 estable.
2. Descarga el proyecto fuente desde GitHub Actions.
3. En Godot, pulsa Importar, selecciona project.godot y ejecuta el proyecto.

También se publicará una compilación portátil para Windows cuando la exportación de GitHub Actions termine correctamente.

## Controles

- Botón izquierdo en el mundo: acción de la herramienta activa.
- Botón derecho + arrastrar: orbitar la cámara.
- Rueda del ratón: acercar/alejar.
- Botón central + arrastrar: desplazar la cámara.
- V: seleccionar.
- B: colocar.
- X: eliminar.

Los bloques se representan con cubos de color provisionales. La aplicación conserva su identificador exacto en el catálogo; las texturas originales de Minecraft se incorporarán en una fase posterior, sin redistribuir recursos del juego.

## Limitaciones de esta versión

Todavía no están implementados guardar/exportar salas, losas a media altura, reemplazar, copiar/pegar, clonar, rotar, reflejar, modo espejo ni exportación NBT. Se incorporarán en las siguientes versiones.
