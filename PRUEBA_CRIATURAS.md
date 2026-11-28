# Prueba del sistema de criaturas especiales

## Estado de este paquete

Este paquete contiene el proyecto fuente actualizado. No incluye un JAR compilado: en el entorno de preparación no se pudo descargar Gradle desde `services.gradle.org` (fallo DNS), por lo que la compilación no llegó a ejecutarse.

## Requisitos de compilación

- Minecraft 1.21.1
- Java 21 para compilar el mod
- La plantilla del proyecto indica que Gradle/Loom 1.19.3 requiere ejecutar Gradle con Java 25. Si se usa esa combinación, hay que tener también disponible el JDK 21 para el toolchain de compilación.
- Conexión a Internet la primera vez para que Gradle descargue la distribución y dependencias.

## Compilar

Desde la carpeta del proyecto:

```bash
./gradlew build
```

En Windows:

```bat
gradlew.bat build
```

El JAR, si la compilación termina correctamente, se genera en `build/libs/`.

## Probar en Minecraft

1. Copia el JAR compilado a la carpeta `mods` de una instalación Fabric 1.21.1.
2. Inicia el mundo con Fabric Loader y Fabric API instalados.
3. Entra en un mundo y avanza al día 10, o usa `/dificultad dia 10` como operador.
4. Abre la GUI con la tecla O y entra en **Criaturas** para revisar los IDs desbloqueados del nivel seleccionado.
5. Las variantes se aplican a nuevas criaturas hostiles que aparezcan o se carguen después de desbloquearlas.
6. Para volver a cargar archivos JSON editados, usa `/dificultad recargar`.

## Configuración

En `config/mi_mod/special_creatures.json` se genera el catálogo de variantes. En `config/mi_mod/levels.json`, cada nivel tiene `unlockedCreatures`. Los desbloqueos se acumulan desde los niveles anteriores.
