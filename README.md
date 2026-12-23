<p align="center"><img src="docs/icon.png" width="160" alt="Silicon Age"></p>

# Silicon Age: From Wafer to ExoTech (NeoForge 1.21.1)

![Minecraft 1.21.1](https://img.shields.io/badge/Minecraft-1.21.1-green) ![NeoForge 21.1.268](https://img.shields.io/badge/NeoForge-21.1.268-orange) ![Java 21](https://img.shields.io/badge/Java-21-blue) ![Beta: 0.1.0](https://img.shields.io/badge/release-Beta%200.1.0-blueviolet)

**[Русский](#русский) | [English](#english)**

---

## Русский

**Silicon Age: From Wafer to ExoTech** для **Minecraft 1.21.1 (NeoForge 21.1.268, Java 21)** — масштабный индустриально-научно-фантастический мод: полный технологический путь от добычи 16 минеральных руд и выращивания монокристаллов кремния по Чохральскому до ЭУФ-литографии, 6 многоблочных индустриальных заводов, Токамака XV, Сингулярного реактора, модульной энергоброни и щитов, Пространственных мостов и измерения **«Подложка (Si-14)»**.

> **Статус:** первая публичная бета-версия (`SiliconAgeBeta-0.1.0`, Pre-release). Весь основной контент портирован, проверен в живой игре и покрыт `141` автоматическим GameTest-ом, но перед обновлением существующего мира рекомендуется делать резервную копию.

### Основные возможности
- **8 уровней напряжения EU (`LV`–`SV`):** энергосеть с реальным напряжением, амперажом, потерями и защитой от перенапряжения; 9 кабелей, 7 трансформаторов с 3D-настройкой граней, мультиблочный Энергобанк (`3x3x3`–`7x7x7`, до `2T EU`), беспроводная передача энергии, Квантовый транслятор и конвертер `EU <-> FE`.
- **Соосная логистика:** 3-канальный узел коммуникаций (`Кабель + Труба + Пневмотруба` в одном блоке) со встроенными 16-слотовыми фильтрами предметов и жидкостей, 5 переносных баков (до `2 048` вёдер), химическая коррозия не-PTFE труб.
- **35 станков, 23 генератора и 6 многоблочных заводов (`5x3x5` и `7x3x7`–`7x5x7`):** полупроводниковая цепочка, процесс Кролля, ЭУФ-литография, автофермы, карьеры `LV`–`XV` до `Y = -64`, Репликатор `XV`, Токамак, Токамак `XV` и Сингулярный реактор `SV` с радиацией и воксельным экранированием.
- **Силовые поля и защита:** Генератор силового поля с защитой от взрывов, мобов, снарядов, радиации и **антимагией** (отражение заклинаний обратно в кастера).
- **Модульная энергоброня, оружие и 4 энергощита (`Nano / Quantum / Exo / Singular`):** энергетические ядра на дейтерии, обязательное охлаждение жидким гелием, `38+` чипов брони и `45` чипов инструментов/клинков/щитов (включая купол «Энергетическое поле» с приватной зоной), Станция обслуживания и Сингулярная станция с 3D-манекеном, консоль `[K]` с персональными биндами и адаптивный интерактивный HUD (перетаскивание и масштаб мышкой, 2 вида отображения).
- **Измерение «Подложка (Si-14)», Посольство-городок и Пространственные мосты:** 28 мобов и NPC, босс Надзиратель пробоя, торговля с Настройщиками, репутация, контракты, отряды (`/scsquad`), Наземный `5x5` и Пространственный `7x7` мосты, Инженерный справочник (`[G]`) и 44 достижения.
- **Интеграции (опциональные):** `JEI`, `EMI`, `Jade`, `AE2`, `Ad Astra`, `Curios`, а также полная совместимость с шейдерами и Sodium (`0` сырых вызовов `GL11`).

### Требования
- **Minecraft:** `1.21.1`
- **NeoForge:** `21.1.268+`
- **Java:** `21`
- **Опционально:** `JEI 19+`, `EMI 1.1+`, `Jade 15+`

### Сборка и тесты (для разработчиков)
Требуется **JDK 21** (настраивается автоматически через Gradle Java Toolchain).

```powershell
# Генерация ресурсов и датапака (DataGen)
.\gradlew.bat runData

# Прогон автоматических тестов (141 NeoForge GameTest)
.\gradlew.bat runGameTestServer

# Сборка мода (build/libs/SiliconAgeBeta-0.1.0.jar)
.\gradlew.bat jar
```

---

## English

**Silicon Age: From Wafer to ExoTech** for **Minecraft 1.21.1 (NeoForge 21.1.268, Java 21)** is a deep semiconductor, industrial, and sci-fi technology mod spanning 8 EU voltage tiers (`LV`–`SV`), 35 processing machines, 23 generators & multiblock reactors, 6 industrial plants, coaxial 3-channel conduits with built-in 16-slot filters, Force Field Generators with Anti-Magic reflection, modular energy armor & 4 energy shields with 80+ upgrade chips, Ground/Space Bridges, and the **Substrate (Si-14)** dimension.

> **Status:** First public beta pre-release (`SiliconAgeBeta-0.1.0`). All core content is ported, live-tested, and verified by `141` automated GameTests. Please back up your worlds before updating.

### Requirements
- **Minecraft:** `1.21.1`
- **NeoForge:** `21.1.268+`
- **Java:** `21`
- **Optional Integrations:** `JEI 19+`, `EMI 1.1+`, `Jade 15+`, `AE2`, `Ad Astra`, `Curios`
