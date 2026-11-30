# Gens - generators server (Paper 1.21.x, Java 21)

Cosmetics-only monetisation (Mojang EULA): nothing purchasable affects gameplay numbers. The only
monetisation hook is the per-player `cosmetics` string set, which no game rule reads.

## Layout
- `core/` pure Java 21, no Bukkit/Paper imports, JUnit 5. All game rules (tiers, upgrade cost,
  production, selling, prestige, leaderboards, save codec).
- `plugin/` thin Paper adapter (listeners, GUIs, commands, file IO). Needs repo.papermc.io, so it is
  behind the `plugin` Maven profile.

## Test the core (no PaperMC access needed)
```
cd server
mvn -q test                      # or: mvn -f server/pom.xml -pl core test
```
Includes the balance simulation (`BalanceSimulationTest`, prints a `SIM ...` line).

## Build the plugin (needs normal internet access to repo.papermc.io)
```
cd server
mvn -Pplugin clean package
# jar: plugin/target/gens-plugin-0.1.0.jar  (core is shaded in)
```
The plugin module has NOT been compiled in the environment it was written in (PaperMC repo blocked);
expect to fix small API mismatches on first build. Paper API version is `1.21.4-R0.1-SNAPSHOT` in
`plugin/pom.xml`; change it to match your server.

## Run a Paper test server
```
mkdir paper-test && cd paper-test
# download a Paper 1.21.x jar from https://papermc.io/downloads/paper  (Java 21 required)
curl -L -o paper.jar "<paper 1.21.x download url>"
echo "eula=true" > eula.txt       # only after you accept https://aka.ms/MinecraftEULA
mkdir plugins && cp ../server/plugin/target/gens-plugin-0.1.0.jar plugins/
java -Xmx2G -jar paper.jar --nogui
```
In game: `/op yourname`, then `/gens` (shop), buy Coal ($100 start balance), place it, `/sell`,
`/baltop`, `/prestigetop`, `/prestige`. Admin: `/gens give <player> <tier> [level]`,
`/gens setbal <player> <amount>`, `/gens reload` (permission `gens.admin`).

## Config
`plugins/Gens/config.yml` (autosave, leaderboard size, optional `game:` overrides), `tiers.yml`,
`messages.yml` (MiniMessage). Player data: `plugins/Gens/players/<uuid>.dat`, written via temp file +
atomic move.
