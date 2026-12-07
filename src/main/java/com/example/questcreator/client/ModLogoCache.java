package com.example.questcreator.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ModLogoCache {
    private static final Map<String, ResourceLocation> LOGOS = new HashMap<>();
    private static final Set<String> ERRORED_LOGOS = new HashSet<>();
    private static boolean initialized = false;

    private ModLogoCache() {}

    public static void init(Minecraft mc) {
        if (initialized) return;
        initialized = true;

        ModList.get().getMods().forEach(modInfo -> {
            String modId = modInfo.getModId();
            if (modId.equals("minecraft") || modId.equals("neoforge")) return;
            if (LOGOS.containsKey(modId) || ERRORED_LOGOS.contains(modId)) return;

            Optional<String> logoFile = modInfo.getLogoFile();
            if (logoFile.isEmpty() || logoFile.get().isEmpty()) return;

            try {
                // Прямое чтение файла из .jar мода
                Path logoPath = modInfo.getOwningFile().getFile().findResource(logoFile.get());
                try (InputStream is = Files.newInputStream(logoPath)) {
                    NativeImage image = NativeImage.read(is);
                    if (image.getWidth() != image.getHeight()) {
                        image.close();
                        throw new java.io.IOException("Logo is not square: " + logoFile.get());
                    }
                    String safeId = modId.toLowerCase().replaceAll("[^a-z0-9_]", "_");
                    ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(
                            "questcreator", "mod_logo/" + safeId);
                    mc.getTextureManager().register(loc, new DynamicTexture(image));
                    LOGOS.put(modId, loc);
                }
            } catch (Throwable t) {
                ERRORED_LOGOS.add(modId);
                System.err.println("Failed to load logo for mod: " + modId + " (" + t.getMessage() + ")");
            }
        });
    }

    public static ResourceLocation getLogo(String modId) {
        return LOGOS.get(modId);
    }
}