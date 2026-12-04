# Reinicio de salas de Minas — 1.2.19

## Estado de las salas

- En el primer inicio con esta versión, se eliminan las 14 áreas de plantillas originales del Mirror.
- También se eliminan las plantillas personalizadas de Minas registradas en la configuración activa del mundo y en la configuración global.
- Se vacía la lista de plantillas de salas de Minas y se desactiva la recreación automática de las salas originales.
- Las plantillas de portales se mantienen: usan una lista independiente y no forman parte del reinicio de salas.
- Las salas que ya se hubieran generado dentro de instancias de dungeon existentes no se modifican.

## Crear salas desde cero

Las nuevas salas se añadirán individualmente desde el Mirror. Una vez registradas, se guardarán en la configuración de Minas y podrán utilizarse en la generación de nuevas dungeons. El reinicio se ejecuta una sola vez por mundo; no volverá a borrar las salas que se creen después.

## Compilación

- Minecraft: 1.21.1
- Fabric Loader: 0.20.1
- Java toolchain: 25
- Versión del mod: 1.2.19
