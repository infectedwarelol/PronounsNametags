# PronounsNametags

Created by [@infectedwarelol](https://github.com/infectedwarelol).

![The pronoun menu with a pride flag head for every option](screenshots/menu.png)

PronounsNametags is a Paper 1.21.11 plugin that lets players pick their pronouns from a menu of pride flag heads, or type their own. The pronouns then show next to their name in nametags, the tab list and chat. It works with PlaceholderAPI, LuckPerms and TAB, saves each player to their own file and runs on Folia.

| Custom pronouns | In chat | Menu after picking |
| --- | --- | --- |
| ![The chat prompt asking for custom pronouns](screenshots/custom-prompt.png) | ![A chat message with the fae/faer/faers tag](screenshots/custom-chat.png) | ![The menu again with custom pronouns set](screenshots/menu-custom-selected.png) |

## Install

Download the jar from the releases, or build it yourself:

```bash
git clone https://github.com/infectedwarelol/PronounsNametags.git
cd PronounsNametags
./gradlew build
```

The jar is in `build/libs`. Drop it in your server's `plugins` folder and restart. You need Paper 1.21.11 or newer and Java 21. PlaceholderAPI, LuckPerms and TAB are optional.

## Use

| Command | Action | Permission |
| --- | --- | --- |
| `/pronouns` | Open the menu | `pronounsnametags.pronouns` (everyone) |
| Name tag in the menu | Type your own pronouns in chat | `pronounsnametags.custom` (everyone) |
| `/pronounsnametags set (player) (pronouns)` | Set a player's pronouns | `pronounsnametags.set` (op) |
| `/pronounsnametags clear (player)` | Clear a player's pronouns | `pronounsnametags.set` (op) |
| `/pronounsnametags reload [module]` | Reload the configs | `pronounsnametags.reload` (op) |
| `/pronounsnametags modules`, `enable`, `disable` | Manage modules | `pronounsnametags.modules` (op) |

## What it does

- **Menu.** 26 pronoun options, each with its own pride flag head, color and lore. Click one to pick it, click Remove to clear it. Options, slots, colors, sounds and every message are in `modules/Pronouns/`.
- **Custom pronouns.** Click the name tag, type your pronouns in chat and they are saved like the others. Up to 20 letters, numbers, spaces and `/ - ' .`, so no color codes or tags get through. Type `cancel` to stop.
- **Nametags, tab list and chat.** The tag sits after the player's name. Chat keeps your current format and adds the tag, or uses its own format with the LuckPerms prefix.
- **Placeholders.** `%pronounsnametags_pronouns%`, `_pronouns_colored`, `_color`, `_id`, `_tag`, `_has_pronouns`, `_subject`, `_object` and `_possessive`.
- **TAB.** When TAB is installed the plugin leaves nametags and the tab list to TAB. Put `%pronounsnametags_tag%` in your TAB config.
- **Text.** `&` codes and `&#RRGGBB` hex by default, MiniMessage tags like `<gold>` also work.

The flag heads come from minecraft-heads.com. [docs/head-textures.md](docs/head-textures.md) lists which flag each option uses.
