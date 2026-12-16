package com.sc.fluid;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

/**
 * All 25 fluids of the silicon chain, in the exact registration order of the legacy
 * {@code ModFluids.init()}. 1.21.1 registry ids are snake_case; {@link #textureStem()} keeps the
 * legacy texture/lang stem ({@code crudeoil}, {@code liquidhelium}, ...) used by
 * {@code assets/siliconage/textures/block/fluids/<stem>_still.png} and {@code "fluid." + stem}.
 */
public enum SCFluidId {

    HCL("hcl", "hcl", 0xFFC8D87A, false, true, "hydrogen_chloride"),
    SIHCL3("sihcl3", "sihcl3", 0xFFB8C8D0, false, false, "trichlorosilane"),
    HYDROGEN("hydrogen", "hydrogen", 0xFFD8E8FF, true, false, "hydrogen"),
    OXYGEN("oxygen", "oxygen", 0xFF9EC8F0, true, false, "oxygen"),
    NITROGEN("nitrogen", "nitrogen", 0xFFC8C0E8, true, false, "nitrogen"),
    ARGON("argon", "argon", 0xFFB890F0, true, false, "argon"),
    KRYPTON("krypton", "krypton", 0xFFD8F0E0, true, false, "krypton"),
    FLUORINE("fluorine", "fluorine", 0xFFF0E890, true, true, "fluorine"),
    PHOTORESIST("photoresist", "photoresist", 0xFFD05A28, false, false, "photoresist"),
    DEVELOPER("developer", "developer", 0xFF7AD0C0, false, false, "developer"),
    HF("hf", "hf", 0xFFA8E0B8, false, true, "hydrofluoric_acid"),
    PH3("ph3", "ph3", 0xFFD8A8D8, true, false, "phosphine"),
    BCL3("bcl3", "bcl3", 0xFFC8C8C8, true, true, "boron_trichloride"),
    ASH3("ash3", "ash3", 0xFFD8D0A0, true, false, "arsine"),
    NAOH("naoh", "naoh", 0xFFE8E8F0, false, false, "sodium_hydroxide"),
    CHLORINE("chlorine", "chlorine", 0xFFC0D840, true, false, "chlorine"),
    STEAM("steam", "steam", 0xFFE8E8E8, true, false, "steam"),
    CRUDE_OIL("crude_oil", "crudeoil", 0xFF2A2018, false, false, "crude_oil"),
    DIESEL("diesel", "diesel", 0xFFD0A030, false, false, "diesel"),
    LIQUID_HELIUM("liquid_helium", "liquidhelium", 0xFFB0F0FF, false, false, "helium"),
    DEUTERIUM("deuterium", "deuterium", 0xFFA0A8F0, true, false, "deuterium"),
    TICL4("ticl4", "ticl4", 0xFFE8E4C8, false, false, "titanium_tetrachloride"),
    HEAVY_WATER("heavy_water", "heavywater", 0xFF3A62C0, false, false, "heavy_water"),
    SINGULAR_MATTER("singular_matter", "singularmatter", 0xFFC85AFF, false, false, "singular_matter"),
    ZRCL4("zrcl4", "zrcl4", 0xFFD8E0B0, false, true, "zirconium_tetrachloride");

    private final String id;
    private final String textureStem;
    private final int colorArgb;
    private final boolean gaseous;
    private final boolean corrosive;
    private final String commonTagName;

    SCFluidId(String id, String textureStem, int colorArgb, boolean gaseous, boolean corrosive, String commonTagName) {
        this.id = id;
        this.textureStem = textureStem;
        this.colorArgb = colorArgb;
        this.gaseous = gaseous;
        this.corrosive = corrosive;
        this.commonTagName = commonTagName;
    }

    /** 1.21.1 registry id (snake_case), e.g. {@code crude_oil}. */
    public String id() {
        return id;
    }

    /** Flowing fluid registry id: {@code flowing_<id>}. */
    public String flowingId() {
        return "flowing_" + id;
    }

    /** Bucket item registry id: {@code bucket_<id>}. */
    public String bucketId() {
        return "bucket_" + id;
    }

    /** Exact texture stem: {@code block/fluids/<stem>_still.png}, also the lang key stem. */
    public String textureStem() {
        return textureStem;
    }

    /** Legacy lang key, {@code "fluid." + textureStem}. */
    public String legacyLangKey() {
        return "fluid." + textureStem;
    }

    /** Base texture colour, ARGB, for GUI gauges. */
    public int colorArgb() {
        return colorArgb;
    }

    public boolean isGaseous() {
        return gaseous;
    }

    /** Corrosive to non-PTFE pipes (see {@link CorrosiveFluids}). */
    public boolean isCorrosive() {
        return corrosive;
    }

    /** Common tag path name under the {@code c} namespace, e.g. {@code hydrogen_chloride}. */
    public String commonTagName() {
        return commonTagName;
    }

    /** Common tag, e.g. {@code c:hydrogen_chloride}. */
    public TagKey<Fluid> commonTag() {
        return FluidTags.create(ResourceLocation.fromNamespaceAndPath("c", commonTagName));
    }
}
