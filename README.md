<p align="center"><img src="docs/icon.png" width="160" alt="Silicon Age"></p>

# Silicon Age: From Wafer to ExoTech (NeoForge 1.21.1)

![Minecraft 1.21.1](https://img.shields.io/badge/Minecraft-1.21.1-green) ![NeoForge 21.1.268](https://img.shields.io/badge/NeoForge-21.1.268-orange) ![Java 21](https://img.shields.io/badge/Java-21-blue) ![Status: alpha-port](https://img.shields.io/badge/status-port%20in%20progress-yellow)

**[Русский](#русский) | [English](#english)**

---

## Русский

Порт индустриального и научно-фантастического мода **Silicon Age: From Wafer to ExoTech** на **Minecraft 1.21.1 (NeoForge 21.1.268, Java 21)**: путь от добычи 16 минеральных руд и выращивания монокристаллов кремния по Чохральскому до ЭУФ-литографии, многоблочных заводов, Токамака XV, Сингулярного реактора, энергоброни и измерения «Подложка (Si-14)».

### Сборка и тесты (для разработчиков)
Требуется **JDK 21** (настраивается автоматически через Gradle Java Toolchain).

```powershell
# Генерация ресурсов и датапака (DataGen)
.\gradlew.bat runData

# Прогон автоматических тестов (SelfTest + NeoForge GameTest Server)
.\gradlew.bat runGameTestServer

# Сборка мода (build/libs/)
.\gradlew.bat build
```

---

## English

Official **Minecraft 1.21.1 (NeoForge 21.1.268, Java 21)** port of **Silicon Age: From Wafer to ExoTech** — a deep semiconductor, industrial, and sci-fi technology mod spanning 8 EU voltage tiers (`LV`–`SV`), 35 processing machines, 22 generators & multiblock reactors, 6 industrial plants, energy suits, and the *Substrate (Si-14)* dimension.
