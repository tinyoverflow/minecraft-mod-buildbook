<img src="https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/title.png" alt="Buildbook" width="100%">

**What do I still need?** Write down the materials for your next build, and Buildbook counts them while you collect and build. A small note on your screen always shows what is missing.

[![Buildbook: watch the tutorial on YouTube](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/video.jpg)](https://youtu.be/NMjK5jLjOhw)

It runs entirely on your client. The server needs nothing installed, so it works in singleplayer, on vanilla servers and on large networks alike.

## How it works

1. Press **J** to open the book.
2. Click **+**, choose an item and set how many you need. Or point at an item in any inventory and press **J** to write it down.
3. Collect. The note counts down, and a message tells you when you have enough of something and when everything is together.
4. Start building. If you set a [building site](#building-sites), what you have already placed counts too.

![The shopping list, with the planks that are built, carried, stored and still missing](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/list.png)

The bars show where your materials are: **blue** is built, **green** is in your inventory, **gold** is in your storage, and the rest is missing.

## Several projects

Every project has its own list, name and icon. One of them is on your note, and you can switch with the small arrow next to its name.

![The list of projects, and the materials of one of them](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/projects.png)

## Building sites

Tell Buildbook where you build, and it counts the blocks you have placed there. Click the button next to the name of a project and choose **Mark it out yourself**. Your view leaves your body and flies to where you want to build, but not through walls:

1. **The ground:** click one corner, then the opposite one.
2. **The height:** look up or down until the frame is as high as your house will be, and click.
3. **The rest:** pull at the golden handles on the corners and sides until everything fits, then right-click.

The mouse wheel does the same block by block. You can also mark a place in the air or below the ground. To change the size later, click the same button and choose **Change the size**. What you have built stays counted.

![Flying above an unfinished house, with a green frame and golden handles around the building site](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/camera.jpg)

What stood there before does not count, unless you say so. If you take a block away again, it is missing again.

Without a building site, you tick off yourself what is done.

## Together with Litematica

With [Litematica](https://modrinth.com/mod/litematica), a schematic you have placed can be the building site. Buildbook takes the materials from it and checks if every block is in the right place.

| In the world | In the book |
| --- | --- |
| ![A half-finished house with the rest of the schematic shining through](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/plan.jpg) | ![The stairs in the list have a red exclamation mark, because some are placed wrong](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/wrong.png) |
| The note lists what the schematic still needs. | **Red exclamation mark:** some of these are turned the wrong way. |

## Together with Stashbook

With [Stashbook](https://github.com/tinyoverflow/minecraft-mod-stashbook), Buildbook also knows what is in your storage and in which chests. Press **H**, and everything your project still needs is highlighted:

| In the world | In the open container |
| --- | --- |
| ![A chest and a barrel highlighted in yellow](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/fetch.jpg) | ![An open chest, the needed items have a green background](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/fetch-slots.png) |

Without Stashbook, **H** still marks the needed items in every container you open.

## Features

- **Shopping list:** search and sort it by name, progress or what is still missing. What is finished moves to the bottom.
- **Projects:** as many as you like, separate for each server and world.
- **Note on your screen:** on paper or plain, left or right, or not at all.
- **Counts what is packed:** items in shulker boxes and bundles you carry are found too.
- **Building sites:** a frame in the world that you can pull into shape, or a schematic from Litematica.
- **Three looks:** light book, dark book, or the textures of your resource pack.
- **Languages:** English and German.

| Dark design | Settings |
| --- | --- |
| ![The shopping list in the dark design](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/dark.png) | ![The settings, with a preview of the note](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/settings.png) |

## Good to know

- Your client only sees the part of the world around you. While you are far away, a building site keeps the numbers from your last visit.
- A building site counts blocks, no matter who has placed them. Tools, ingots and other things that are not blocks are only counted in your inventory and storage.
- Copper still counts when it gets old or when you wax it.
- Some servers hide ores by sending wrong blocks to your client. There, a building site you marked out inside of solid stone can count too much. Schematics and sites above the ground are hardly affected.

## For resource packs

The handles of a building site are two [Blockbench](https://www.blockbench.net) projects with their textures and animations: [`corner.bbmodel` and `side.bbmodel`](https://github.com/tinyoverflow/minecraft-mod-bookbinder/tree/main/src/main/resources/assets/bookbinder/blockbench). Change them in Blockbench and save them in your pack at the same place, `assets/bookbinder/blockbench/`.

- The animation `show` plays when you look at a handle, and `hide` when you look away. Both have to be there.
- The mod uses cubes, groups and keyframes for position, rotation and scale. Keyframes need plain numbers, not formulas.
- Textures have to be saved inside of the project, which is what Blockbench does unless you turn it off.

## Settings

All settings are in the book, behind the last tab: how the note looks, on which side it is, and if the view flies when you choose corners. There you also choose between the light book, the dark book and the look of your resource pack. All keys can be changed in Minecraft's own controls menu.

## Requirements

- Minecraft 26.3 with [Fabric Loader](https://fabricmc.net/use/)
- [Fabric API](https://modrinth.com/mod/fabric-api)

Buildbook is built with [Bookbinder](https://github.com/tinyoverflow/minecraft-mod-bookbinder), which is already included.

## Your data

Everything stays on your computer. Buildbook sends nothing to anyone. Your projects are saved in the `buildbook` folder of your game directory.

## License

Copyright © 2026 tinyoverflow. Buildbook is open source under the [GNU Lesser General Public License, version 3](https://github.com/tinyoverflow/minecraft-mod-buildbook/blob/main/COPYING.LESSER). You may use it, share it, change it and put it in modpacks. If you pass on a changed version, its source code must be available under the same license.

<!-- modrinth:end -->

## Building

You need JDK 25.

```sh
tools/bookbinder.sh             # once per version of Bookbinder and Stashbook
./gradlew build                 # jar in build/libs
./gradlew runClientGameTest     # tests in a real client, needs a display
```

Add `-PwithoutStashbook` or `-PwithLitematica` to start the game with other mods.
