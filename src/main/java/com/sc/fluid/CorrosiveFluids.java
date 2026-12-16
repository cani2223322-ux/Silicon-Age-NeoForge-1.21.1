package com.sc.fluid;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Thread-safe registry of "агрессивная химия" fluids (§12.3): only PTFE pipes may carry them,
 * any other (metal) pipe corrodes and breaks on sustained contact.
 * <p>
 * Two match modes are kept: exact full ids ({@code namespace:path}) and bare path names
 * ({@code hcl}, {@code hf}, ...) so that a fluid registered under any namespace is still caught.
 */
public final class CorrosiveFluids {

    /** Full fluid ids (namespace:path) explicitly registered as corrosive. */
    private static final Set<ResourceLocation> FULL_IDS = ConcurrentHashMap.newKeySet();
    /** Fluid path names ("hcl", "hf", ...), namespace-independent match. */
    private static final Set<String> PATHS = ConcurrentHashMap.newKeySet();

    static {
        // §12.3 default aggressive chemistry. Dry chlorine, caustic soda, TiCl4 and the dopant
        // hydrides are deliberately absent: they are handled in steel in real plants.
        for (String path : new String[]{"hcl", "hf", "fluorine", "bcl3", "zrcl4"}) {
            registerPath(path);
        }
    }

    private CorrosiveFluids() {
    }

    /**
     * Registers a corrosive fluid by full id. The path portion is also registered, so a fluid
     * registered under another namespace with the same path is treated the same way.
     */
    public static void register(ResourceLocation fluidId) {
        if (fluidId == null) {
            return;
        }
        FULL_IDS.add(fluidId);
        String path = fluidId.getPath();
        if (path != null && !path.isEmpty()) {
            PATHS.add(path);
        }
    }

    /** Registers a corrosive fluid by registry path only ("hcl", "hf", ...). */
    public static void registerPath(String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        PATHS.add(path);
    }

    /** Checks the fluid's registry path and full id. Null-safe. */
    public static boolean isCorrosive(Fluid fluid) {
        if (fluid == null) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(fluid);
        if (key == null) {
            return false;
        }
        return isCorrosivePath(key.getPath()) || FULL_IDS.contains(key);
    }

    /** Stack overload; empty stacks are never corrosive. */
    public static boolean isCorrosive(FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return isCorrosive(stack.getFluid());
    }

    /** Path-only lookup ("hcl", "hf", ...). Null-safe. */
    public static boolean isCorrosivePath(String path) {
        return path != null && PATHS.contains(path);
    }

    /** Immutable snapshot of all registered paths. */
    public static Set<String> allPaths() {
        return Set.copyOf(PATHS);
    }
}
