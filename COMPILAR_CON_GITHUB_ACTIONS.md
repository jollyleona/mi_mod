# Compilar Mi Mod con GitHub Actions

Este proyecto está configurado para compilarse automáticamente en GitHub Actions.
El mod sigue apuntando a Minecraft 1.21.1 y genera bytecode compatible con Java 21
(`java_version=21`). JDK 25 se utiliza como entorno de Gradle/Fabric Loom y como
compilador con `--release 21`.

## Pasos

1. Crea una cuenta o inicia sesión en https://github.com/.
2. En GitHub, pulsa **New repository**.
3. Ponle un nombre, por ejemplo `mi_mod`, y selecciona **Private** si quieres
   mantener el código privado. No marques la opción de crear README, `.gitignore`
   ni licencia: este ZIP ya contiene el proyecto.
4. Descomprime `mi_mod-criaturas-github-actions.zip` en tu ordenador.
5. Abre el repositorio recién creado y pulsa **Add file → Upload files**.
6. Arrastra el CONTENIDO de la carpeta `mi_mod` descomprimida (no la carpeta
   contenedora `mi_mod` como subcarpeta) a GitHub. Comprueba que se suban también
   `.github/workflows/build.yml`, `gradlew`, `gradle/`, `src/` y `build.gradle`.
   GitHub puede ocultar archivos que empiezan por punto en algunos selectores;
   verifica que `.github/workflows/build.yml` aparezca en el repositorio.
7. Escribe `Añadir proyecto y compilación automática` en el mensaje de commit y
   pulsa **Commit changes**.
8. Abre la pestaña **Actions** del repositorio. Debería aparecer el flujo
   **Build Minecraft Mod** y ejecutarse automáticamente tras el commit.
9. Abre la ejecución más reciente. Espera a que termine:
   - Verde (**Success**): compilación correcta.
   - Rojo (**Failure**): abre el paso **Build mod**, copia el registro completo
     del error y compártelo para corregirlo.
10. Si termina correctamente, vuelve al resumen de esa ejecución. En **Artifacts**,
    descarga `mi_mod-minecraft-1.21.1` y descomprime el ZIP descargado.
11. Dentro de `build/libs`, instala en Minecraft el JAR remapeado
    `mi_mod-1.0.0.jar`. No elijas archivos que terminen en `-dev.jar` o
    `-sources.jar`, si aparecen.

## Cuándo se vuelve a compilar

Cada `push` a `main` o `master` y cada `pull_request` ejecuta la compilación.
También puedes iniciarla manualmente en **Actions → Build Minecraft Mod →
Run workflow**.

## Instalación en Minecraft

- Minecraft Java Edition **1.21.1**.
- Fabric Loader compatible con 1.21.1.
- Fabric API para 1.21.1.
- Copia `mi_mod-1.0.0.jar` a la carpeta `mods` del perfil Fabric.

Para un servidor, instala el JAR en `mods` del servidor y asegúrate de que
Fabric API también esté instalado. Conserva una copia de seguridad del mundo
antes de probar versiones modificadas.

## Importante

GitHub Actions compila el código, pero no demuestra por sí solo que todas las
mecánicas funcionen dentro del juego. La primera compilación sirve para detectar
errores de compilación y producir el JAR; después hay que probarlo en Minecraft.
