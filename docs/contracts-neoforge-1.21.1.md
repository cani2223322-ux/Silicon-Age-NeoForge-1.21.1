# Architectural Contracts — Silicon Age (NeoForge 21.1.268 / MC 1.21.1 / Java 21)

Every class authored by **ChatGPT 6.3 Astra** or **DeepSeek** MUST strictly obey these contracts.

## 1. Mod Identity, Paths & Singular Data Folders
- `MODID = "siliconage"` (`SiliconAgeMod.id(path)`). Every `ResourceLocation` path MUST match `^[a-z0-9/._-]+$`.
- **Addon Exclusion:** `SiliconAgeAE2` is NOT ported. Do NOT add `MeConduitBridgeSC`, `ConduitKind.ME`, or `FactoryMEJobsSC`. External mods (including AE2 19.2, Mekanism, Pipez, Modern Dynamics) interact via standard NeoForge capabilities (`Capabilities.ItemHandler.BLOCK`, `Capabilities.FluidHandler.BLOCK`, `Capabilities.EnergyStorage.BLOCK`) and `#c:*` tags.
- **MC 1.21 Singular Data Directories (`pack_format = 48`):**
  - `data/<ns>/recipe/` (NEVER `recipes/`)
  - `data/<ns>/loot_table/` (NEVER `loot_tables/`)
  - `data/<ns>/advancement/` (NEVER `advancements/`)
  - `data/<ns>/structure/` (NEVER `structures/`)
  - `data/<ns>/tags/block/`, `data/<ns>/tags/item/`, `data/<ns>/tags/fluid/`, `data/<ns>/tags/entity_type/`
- **Localization Rules:** Never emit `U+00D7` (`×`, use ASCII `x`) or guillemets `«»` in `ru_ru.json` (use `„...“`).

## 2. Immutable `DataComponentType<T>` (`com.sc.component.SCDataComponents`)
- **FORBIDDEN inside component records:** raw `ItemStack`, `List<ItemStack>`, `FluidStack`, `CompoundTag`, arrays, or mutable collections (in 1.21.1 `ItemStack.equals` is identity `==`, breaking stacking and network sync!).
- **REQUIRED wrappers:**
  - `ItemContainerContents` for stored item/upgrade lists.
  - `SimpleFluidContent` (`net.neoforged.neoforge.fluids.SimpleFluidContent`) for stored fluid tanks.
  - `CustomData` (`net.minecraft.world.item.component.CustomData`) for extra NBT (always via `copyTag()`).
- Every `DataComponentType<T>` MUST register both `.persistent(Codec<T>)` and `.networkSynchronized(StreamCodec<RegistryFriendlyByteBuf, T>)` and satisfy value-based `equals`/`hashCode` after round-trip.

## 3. Energy & BlockEntity Lifecycle (`com.sc.energy` & `com.sc.blockentity`)
- **Voltage Tiers (`Tier`):** `LV(32, 3200L)`, `MV(128, 12800L)`, `HV(512, 51200L)`, `EV(2048, 204800L)`, `IV(8192, 819200L)`, `QV(16384, 1638400L)`, `XV(32768, 3276800L)`, `SV(131072, 13107200L)`. All energy storage/transfer math uses **`64-bit long`** (supports 700M EU Singular Reactor and multi-billion EU Energy Bank without overflow).
- **Mandatory `powerOn` Gate:**
  - When `!isEffectivePowerOn()` (`!powerOn` or blocked by `redstoneMode`), `demandedEnergy()` MUST return `0L`, `offerableEnergy()` MUST return `0L`, and `receiveEnergy(...)` MUST return `0L` **before** any overvoltage check (an OFF machine on an `SV` line never explodes!).
  - **Placement vs Restart:**
    - `applyPlacedFromItem(ItemStack)`: restore upgrades FIRST (expanding buffer & tank capacity), then restore `energy` and `tanks`, then **FORCE `setPowerOn(false)`**!
    - `loadAdditional(CompoundTag, HolderLookup.Provider)`: restore `schemaVersion` (default `1`), upgrades FIRST, then `energy`/`tanks`, and **PRESERVE saved `powerOn`** so running factories survive chunk/server restarts!
- **Anti-Dupe Dismantle & Break Contract:**
  - Upgrades, stored `energy`, and internal `tanks` belong exclusively to the dropped machine `ItemStack` (`SCDataComponents.SAVED_MACHINE`), populated either by `ItemWrenchSC` dismantle or the block's `LootTable` (`CopyComponentsFunction` / `BlockEntity.saveToItem`).
  - `Block.onRemove` drops **ONLY loose working inventory slots** (inputs/outputs/fuel/battery), NEVER the upgrade slots saved into the item!
- **Capability Cache Invalidation:** Call `level.invalidateCapabilities(worldPosition)` whenever side modes, multiblock structure state, or exposed handlers change.
- **Iterative `EnergyNetSC`:** Strictly iterative BFS (zero recursion -> zero `StackOverflowError`), per-`ServerLevel` network cache, never load unloaded chunks (`!level.hasChunkAt(pos)`), protect active energy blocks/multiblocks with `#c:relocation_not_supported` and `#create:non_movable`.

## 4. Menu Sync (`64-bit long`) & Holographic Client Rendering
- **Menu Slot Order:** Player main inventory `9..35`, **hotbar strictly `0..8`** (never `36 + col`). Every input `Slot.mayPlace` and `quickMoveStack` checks machine slot validity.
- **64-bit Sync:** Do NOT truncate `long` EU values into vanilla 16-bit `ContainerData`. Send `MenuStateSyncPayload` (`CustomPacketPayload` with `VAR_LONG` array and `FluidStack.OPTIONAL_STREAM_CODEC` list) to players viewing the menu. Validate every client `MenuButtonClickPayload` on the server (`containerId`, `stillValid(player)`, range check).
- **Shader-Safe Rendering:** Never mutate raw `GL11` state or flush foreign buffers (must coexist with `Create 6 Flywheel`, `Sable 2.0.6`, `Veil 4.3.2`, `Lodestone`). Use `GuiGraphics.fill` / `fillGradient` / `blit` and `PoseStack` + `MultiBufferSource` + `RenderType`.

## 5. Early Manual Coverage Registry (`SCBookLinks`)
- Every registered content `Block` and `Item` MUST register a non-empty handbook entry key in `SCBookLinks.bind(ItemLike, String)` at registration time. GameTests assert 100% coverage in every phase.
