package com.sc.material;

/**
 * The 5 material item kinds of the ore-processing chain (crushed ore -> purified crushed ore ->
 * dust / tiny dust / ingot), named in snake_case for registry ids, texture names and lang keys.
 *
 * <p>{@link #idPrefix()} is the registry-path / texture / unlocalized-name prefix
 * (e.g. {@code "crushed_ore"} -> {@code "crushed_ore_copper"}).</p>
 *
 * <p>{@link #commonTagFolder()} is the folder segment used under the shared {@code c:} tag
 * namespace (e.g. {@code c:crushed_ores/copper}).</p>
 */
public enum MaterialItemKind {

    CRUSHED_ORE("crushed_ore", "crushed_ores"),
    PURIFIED_CRUSHED_ORE("purified_crushed_ore", "purified_ores"),
    DUST("dust", "dusts"),
    DUST_TINY("dust_tiny", "tiny_dusts"),
    INGOT("ingot", "ingots");

    private final String idPrefix;
    private final String commonTagFolder;

    MaterialItemKind(String idPrefix, String commonTagFolder) {
        this.idPrefix = idPrefix;
        this.commonTagFolder = commonTagFolder;
    }

    /** Registry-path / texture / lang-key prefix, e.g. {@code "dust"} -> item id {@code "dust_copper"}. */
    public String idPrefix() {
        return idPrefix;
    }

    /** Tag folder under the common {@code c:} namespace, e.g. {@code "tiny_dusts"}. */
    public String commonTagFolder() {
        return commonTagFolder;
    }
}
