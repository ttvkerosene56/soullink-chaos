# SoulLinkChaos (Paper 1.21+)

A **Shared Health / Soul-Link Chaos** event plugin for Minecraft **Paper 1.21+**. Automatically pairs or groups players into linked squads where damage, healing, absorption, hunger, and death are shared—with optional chaos twists like timed squad shuffles, shared potions, soul tethers, double damage, and moon bounce.

## Features
- **Auto Squad Pairing**: Pair all online players into duos, trios, or custom squad sizes with configurable overflow handling (`ADD_TO_EXISTING`, `SMALLER_SQUAD`, `SOLO`) and automatic late-joiner assignment.
- **Shared Fate Sync**: Syncs health, damage (with hurt animation & optional blame notification), healing, golden absorption hearts, hunger/saturation, and linked squad deaths.
- **Totem of Undying Support**: Popping a Totem saves the entire squad and syncs post-totem health.
- **Chaos Twists**:
  - **Auto-Shuffle**: Periodically reshuffles everyone into new squads with a BossBar countdown and title/sound warning.
  - **Soul Tether (`tether`)**: Squadmates must stay within range of each other or take tether damage with redstone particle warnings.
  - **Potion Link (`potions`)**: Potion effects spread across the whole squad.
  - **Double Trouble (`double`)**: Multiplies incoming damage by 1.5x.
  - **Moon Bounce (`gravity`)**: Grants Jump Boost & Slow Falling to all squads.
  - **Random Rotator (`random`)**: Automatically cycles surprise twists on a timer.
- **Event HUD**: Live Adventure BossBar, per-player ActionBar with teammates & HP, and colored Scoreboard teams with optional friendly-fire protection.

## Commands
Alias: `/sl`, `/soul`

| Command | Permission | Description |
| --- | --- | --- |
| `/soullink start [size]` | `soullink.admin` | Auto-pair online players & start the event |
| `/soullink stop` | `soullink.admin` | Stop the event and clear all links/teams |
| `/soullink shuffle` | `soullink.admin` | Immediately reshuffle all squads |
| `/soullink link <p1> <p2> [...]` | `soullink.admin` | Manually link specific players |
| `/soullink unlink <player>` | `soullink.admin` | Unlink a player from their squad |
| `/soullink twist <type> [on\|off]` | `soullink.admin` | Toggle twists (`shuffle`, `hunger`, `potions`, `tether`, `double`, `gravity`, `random`, `none`) |
| `/soullink list` | `soullink.use` | List all active squads and health |
| `/soullink info [player]` | `soullink.use` | Check your or another player's squad |
| `/soullink reload` | `soullink.admin` | Reload `config.yml` |

## Build & Install
```bash
mvn clean package
```
Copy `target/SoulLinkChaos-1.0.0.jar` into your Paper 1.21+ server's `plugins/` folder and restart.
