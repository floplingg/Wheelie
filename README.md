# Wheelie

A small client-side Fabric mod for Minecraft **1.21.11** with two prize games. Press **G** to open it (you can rebind it under Controls → Wheelie).

## 1-5

Five squares. Click one and all five flip over. One random square is the winner and shows the correct prize with an `!` (like `5M!`). The rest show the incorrect prize (like `1M`). The square you picked gets a white outline. Click a square again, or press **Restart**, to play another round.

Settings at the bottom: **Correct prize** and **Incorrect prize**.

## Wheel

A spinning prize wheel. Every option has a name and an **Amount**, which is how many slices it gets on the wheel. It starts with 2 options (5M ×1, 1M ×3). You can add up to 8. Click the wheel or press **Spin**.

## Settings file

Everything is saved to `config/wheelie.json`.

## Building

Needs Java 21. Run `./gradlew build`. The jar ends up in `build/libs/`. Every push also builds on GitHub Actions, and you can download the jar from the run's artifacts.
