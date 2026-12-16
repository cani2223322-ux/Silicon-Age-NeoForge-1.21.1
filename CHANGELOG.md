# Журнал изменений / Changelog — Silicon Age (NeoForge 1.21.1)

## Не выпущено — 0.3.0-alpha (NeoForge 1.21.1)

### Русский
- Начат перенос основного мода Silicon Age с Forge 1.7.10 (`0.2.8`) на NeoForge `21.1.268` (Minecraft `1.21.1`, Java `21`).
- **Фаза 0A:** сборка ModDevGradle `2.0.150`, манифест паритета `legacy-content-manifest.json`, нормализация `1 756` PNG + `192` `.mcmeta` и `38` `.ogg` в `snake_case`, перенос `ru_ru.json` / `en_us.json` (`10 642` ключа).
- **Фаза 0B:** ядро энергосети `EnergyNetSC` (итеративный BFS, определение напряжения по фактическим источникам, потери по дистанции, атомарное списание EU), иммутабельные `SCDataComponents` (`EuCharge`, `SavedMachineData`, `LinkTarget`), 64-битная сетевая синхронизация меню `SCNetwork`, базовые `BlockEntityBaseSC` / `BlockEntityEnergyBase`, голографический UI на `GuiGraphics` без сырых вызовов `GL11`.
- **Фаза 0C (вертикальный срез):** гаечные ключи (`#c:tools/wrench`), все 19 улучшений `UpgradeType`, кабели (медный изолированный LV, вольфрамовый HV), Твердотопливный генератор LV, Дробитель LV (+ `CrusherRecipe`), Стальной переносной бак (8 000 мБ), DataGen (`recipe/`, `loot_table/`, `tags/`), 9/9 GameTests и проверка запуска в сборке из 116 модов (`0` ошибок текстур, `0` крашей).
- **Фаза 1 (сырьё, руды, жидкости и Гевея):** матрица материалов `30x5` (дробленые руды, очищенные руды, пыли, малые кучки, слитки), кремниевая цепочка из `22` стадий (`#c:silicon`), `49` базовых компонентов, `16` руд в камне и глубинном сланце (`32` блока руд + `limestone`, `lead_block`, `lead_glass` и `22` блока металлов), все `25` жидкостей и газов с вёдрами и `Capabilities.FluidHandler.ITEM` (`#c:*`), дерево Гевея (`1x1` и `2x2` с корнями, лианами, надрезами `BlockHeveaCutSC`, чашечкой `BlockLatexCupSC` и ножом `ItemHeveaTapSC`), генерация руд и Гевеи на `Y = -64..320` через `BiomeModifiers`, `13/13` GameTests.

### English
- Started porting core Silicon Age from Forge 1.7.10 (`0.2.8`) to NeoForge `21.1.268` (Minecraft `1.21.1`, Java `21`).
- **Phase 0A:** ModDevGradle `2.0.150` toolchain, `legacy-content-manifest.json`, normalized `1,756` PNG + `192` `.mcmeta` + `38` `.ogg` assets to `snake_case`, migrated `ru_ru.json` / `en_us.json` (`10,642` keys).
- **Phase 0B:** iterative `EnergyNetSC` engine (actual source voltage tracking, distance loss, atomic EU extraction), immutable `SCDataComponents`, 64-bit `SCNetwork` menu sync, `BlockEntityBaseSC` / `BlockEntityEnergyBase`, and shader-safe `GuiGraphics` holographic UI toolkit.
- **Phase 0C (Vertical Slice):** wrenches (`#c:tools/wrench`), all 19 `UpgradeType` items, insulated copper & tungsten cables, Solid Fuel Generator LV, Crusher LV (`CrusherRecipe`), Steel Tank (8,000 mB), DataGen (`recipe/`, `loot_table/`, `tags/`), 9/9 passing GameTests, and live 116-mod pack verification (`0` missing textures, `0` crash reports).
- **Phase 1 (Materials, Ores, Fluids & Hevea):** `30x5` material items, `22`-stage silicon wafer chain (`#c:silicon`), `49` crafting components, `16` stone + deepslate ores (`32` ore blocks + `limestone`, `lead_block`, `lead_glass`, `22` metal storage blocks), all `25` fluids/gases with buckets (`Capabilities.FluidHandler.ITEM`, `#c:*` tags), Hevea rubber trees (`1x1` & `2x2`, tapping cuts, latex cup, tapping knife), NeoForge `BiomeModifiers` worldgen for `Y = -64..320`, and `13/13` passing GameTests.
