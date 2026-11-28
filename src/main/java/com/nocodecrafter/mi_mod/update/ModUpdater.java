package com.nocodecrafter.mi_mod.update;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Optional;
import java.util.jar.JarFile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Stages an update for this mod only. The running JVM cannot safely unload and
 * replace its own classes, so a detached helper swaps the JAR after shutdown.
 */
public final class ModUpdater {
    private ModUpdater() {}

    public static String checkAndSchedule() {
        Optional<ModContainer> ownContainer = FabricLoader.getInstance().getModContainer("mi_mod");
        if (ownContainer.isEmpty()) return "Could not locate the loaded mi_mod installation.";

        ModMetadata ownMetadata = ownContainer.get().getMetadata();
        Version installedVersion = ownMetadata.getVersion();
        Path installedJar = ownContainer.get().getOrigin().getPaths().stream()
                .filter(p -> Files.isRegularFile(p) && p.toString().toLowerCase().endsWith(".jar"))
                .findFirst().orElse(null);
        if (installedJar == null) {
            return "The loaded mi_mod is not installed as a standalone JAR. Automatic replacement is unavailable.";
        }

        Path modsDir = FabricLoader.getInstance().getGameDir().resolve("mods");
        if (!Files.isDirectory(modsDir)) return "The mods folder was not found: " + modsDir;

        Path newestJar = null;
        Version newestVersion = installedVersion;
        try (var files = Files.list(modsDir)) {
            for (Path candidate : files.filter(p -> Files.isRegularFile(p)
                    && p.toString().toLowerCase().endsWith(".jar")
                    && !p.toAbsolutePath().normalize().equals(installedJar.toAbsolutePath().normalize()))
                    .toList()) {
                Optional<JarMod> candidateMod = readMod(candidate);
                if (candidateMod.isPresent() && candidateMod.get().id.equals("mi_mod")
                        && candidateMod.get().version.compareTo(newestVersion) > 0) {
                    newestVersion = candidateMod.get().version;
                    newestJar = candidate;
                }
            }
        } catch (IOException e) {
            return "Could not scan the mods folder: " + e.getMessage();
        }

        if (newestJar == null) {
            return "mi_mod is already up to date (version " + installedVersion.getFriendlyString() + ").";
        }

        Path updateDir = modsDir.resolve(".mi_mod-update");
        Path stagedJar = updateDir.resolve("mi_mod-update.jar");
        Path backupJar = updateDir.resolve("mi_mod-backup-" + installedVersion.getFriendlyString() + ".jar");
        Path script = updateDir.resolve(isWindows() ? "apply-update.ps1" : "apply-update.sh");
        try {
            Files.createDirectories(updateDir);
            Files.copy(newestJar, stagedJar, StandardCopyOption.REPLACE_EXISTING);
            long pid = ProcessHandle.current().pid();
            if (isWindows()) {
                Files.writeString(script, windowsScript(), StandardCharsets.UTF_8);
                new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
                        "-WindowStyle", "Hidden", "-File", script.toString(),
                        Long.toString(pid), installedJar.toAbsolutePath().toString(),
                        stagedJar.toAbsolutePath().toString(), backupJar.toAbsolutePath().toString())
                        .directory(updateDir.toFile()).start();
            } else {
                Files.writeString(script, unixScript(), StandardCharsets.UTF_8);
                script.toFile().setExecutable(true);
                new ProcessBuilder("/bin/sh", script.toString(),
                        Long.toString(pid), installedJar.toAbsolutePath().toString(),
                        stagedJar.toAbsolutePath().toString(), backupJar.toAbsolutePath().toString())
                        .directory(updateDir.toFile()).start();
            }
            return "Update " + installedVersion.getFriendlyString() + " -> "
                    + newestVersion.getFriendlyString() + " prepared. Close Minecraft/server to finish installing it. "
                    + "A backup will be kept in " + backupJar.getFileName() + ".";
        } catch (IOException e) {
            return "Could not prepare the mi_mod update: " + e.getMessage();
        }
    }

    private static Optional<JarMod> readMod(Path jarPath) {
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            var entry = jar.getJarEntry("fabric.mod.json");
            if (entry == null) return Optional.empty();
            try (var reader = new java.io.InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (!json.has("id") || !json.has("version")) return Optional.empty();
                return Optional.of(new JarMod(json.get("id").getAsString(),
                        Version.parse(json.get("version").getAsString())));
            }
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static String windowsScript() {
        return "$ErrorActionPreference = 'Stop'\n"
                + "$pidToWait = [int]$args[0]\n$target = $args[1]\n$staged = $args[2]\n$backup = $args[3]\n"
                + "try { Wait-Process -Id $pidToWait -ErrorAction SilentlyContinue; Start-Sleep -Seconds 2; "
                + "if (Test-Path $target) { Copy-Item -LiteralPath $target -Destination $backup -Force }; "
                + "Move-Item -LiteralPath $staged -Destination $target -Force } "
                + "catch { if ((Test-Path $backup) -and !(Test-Path $target)) { Copy-Item -LiteralPath $backup -Destination $target -Force }; "
                + "Add-Content -LiteralPath (Join-Path $PSScriptRoot 'update-error.log') -Value $_.Exception.Message }\n";
    }

    private static String unixScript() {
        return "#!/bin/sh\n"
                + "PID=\"$1\"; TARGET=\"$2\"; STAGED=\"$3\"; BACKUP=\"$4\"\n"
                + "while kill -0 \"$PID\" 2>/dev/null; do sleep 2; done\n"
                + "sleep 2\n"
                + "if [ -f \"$TARGET\" ]; then cp -p \"$TARGET\" \"$BACKUP\" || exit 1; fi\n"
                + "if cp \"$STAGED\" \"$TARGET\"; then rm -f \"$STAGED\"; "
                + "else [ ! -f \"$BACKUP\" ] || cp \"$BACKUP\" \"$TARGET\"; "
                + "echo 'mi_mod update failed' > \"$(dirname \"$STAGED\")/update-error.log\"; fi\n";
    }

    private record JarMod(String id, Version version) {}
}
