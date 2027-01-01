<img src="https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/title.png" alt="Buildbook" width="100%">

**What do I still need, and where does it go?** Buildbook shows schematics in your world, writes the shopping list for them and counts while you build. If a block is wrong, it tells you right away.

[![Buildbook: watch the trailer on YouTube](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/video.jpg)](https://youtu.be/MyiVn9jIBkA)

New to Buildbook? The [tutorial series](https://www.youtube.com/playlist?list=PLHLnQ_e3T1w0) shows everything in five short parts.

It runs entirely on your client. The server needs nothing installed, so it works in singleplayer, on vanilla servers and on large networks alike.

## How it works

1. Press **J** to open the book, and drag a schematic into the window.
2. Click **Place in the world** and move it to the right place.
3. Collect. The list is already written, and a small note on your screen shows what is missing.
4. Build. Every block in the right place counts, until everything is done.

![A half-built windmill, with the rest of the schematic shining through and the note on the left](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/build.jpg)

You don't need a schematic. Buildbook is also a [shopping list](#shopping-list) for everything you build without one.

## Schematics

Buildbook reads `.litematic`, `.schem` and `.nbt` files. Drag them into the window, or click the import button and choose them. You can sort them into folders, search them, and turn each one around before you place a single block.

![The schematics in their folders, with a model of the windmill, its size and its materials](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/schematics.png)

### Find the right place

Your view leaves your body and flies around the building, but not through walls:

- Pull at the **arrows** in the middle to move it.
- Click the **ring** to turn it.
- Pull at the **golden handles** to build only a part of it.

The mouse wheel does the same step by step. Right-click when everything fits. You can still move it later with the button next to the name of the project.

![A translucent windmill with a green frame, golden handles, arrows and a ring](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/place.jpg)

### Build it

What is missing shines through, and what you have placed becomes solid. Only blocks in the right place that are turned the right way count.

| Wrong blocks | Layer by layer |
| --- | --- |
| ![A stair with an orange sign, and a note above it that says which way it should face](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/sign.jpg) | ![The same windmill, but only its lowest layers can be seen](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/layers.jpg) |
| Wrong blocks turn red and get a small sign. Look at it, and it says what is there and what should be. | Too much at once? The slider **Visible layers** in the project hides everything above. |

Buildbook can also go up by itself and show the next layer when one is finished. Signs, item frames, paintings and armor stands belong to the schematic as well.

- **Leave something out:** you don't want the grass or the lanterns? Point at a material in the project and click the small cross. It no longer counts and disappears from the world. What you left out has its own heading at the end of the list, and the small plus brings it back.
- **Only what you carry:** at the building site, the note lists what you can build with right now. First comes your hotbar, then the rest of your inventory. If you have nothing for it, you see what is missing in the current layer.
- **The last blocks:** if only five of the block in your hand are missing, their places light up, even through walls. You can change the number.

### Save your own builds

Click the disk above your schematics and [mark out](#building-sites) what you have built. Give it a name, and it is in your book, ready to be built again somewhere else. The files also work in Litematica, WorldEdit and other programs.

![A house in a green frame with golden handles, ready to be saved](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/save.jpg)

## Shopping list

Without a schematic, you write the list yourself. Click **+**, choose an item and set how many you need. Or point at an item in any inventory and press **J** to write it down.

![The shopping list, with the planks that are built, carried, stored and still missing](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/list.png)

The bars show where your materials are: **blue** is built, **green** is in your inventory, **gold** is in your storage, and the rest is missing. A message tells you when you have enough of something and when everything is together.

## Several projects

Every project has its own list, name and icon. One of them is on your note, and you can switch with the small arrow next to its name. What is done can go to the archive.

![The list of projects, and the windmill with its progress and its materials](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/projects.png)

## Building sites

Without a schematic, Buildbook can still count what you have built. Tell it where you build. Click the button next to the name of a project and choose **Mark it out yourself**. Again, your view flies to where you want to build:

1. **The ground:** click one corner, then the opposite one.
2. **The height:** look up or down until the frame is as high as your house will be, and click.
3. **The rest:** pull at the golden handles on the corners and sides until everything fits, then right-click.

The mouse wheel does the same block by block. You can also mark a place in the air or below the ground. To change the size later, click the same button and choose **Change the size**. What you have built stays counted.

![Flying above an unfinished house, with a green frame and golden handles around the building site](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/camera.jpg)

What stood there before does not count, unless you say so. If you take a block away again, it is missing again.

Without a building site, you tick off yourself what is done.

## Together with Litematica

You don't need [Litematica](https://modrinth.com/mod/litematica), but both get along. A schematic that you have placed with Litematica can be the building site of a project, too. Buildbook then takes the materials from it and counts what is in the right place. Materials you leave out are still shown by Litematica itself.

## Together with Stashbook

With [Stashbook](https://github.com/tinyoverflow/minecraft-mod-stashbook), Buildbook also knows what is in your storage and in which chests. Press **H**, and everything your project still needs is highlighted:

| In the world | In the open container |
| --- | --- |
| ![A chest and a barrel highlighted in yellow](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/fetch.jpg) | ![An open chest, the needed items have a green background](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/fetch-slots.png) |

Without Stashbook, **H** still marks the needed items in every container you open.

## Features

- **Schematics:** `.litematic`, `.schem` and `.nbt`, with folders, search and a model you can turn, by day or at night.
- **Placing:** arrows, a ring and handles in the world instead of commands.
- **Checking:** wrong and turned blocks are red, with a sign that says what should be there.
- **Note blocks:** a wrong note is marked too, and the sign says how often to right-click.
- **Your choice:** leave out materials of a schematic, separately for each project.
- **Last blocks:** the places you have missed light up through walls.
- **Saving:** mark out a building and save it as a schematic.
- **Shopping list:** search and sort it by name, progress or what is still missing. What is finished moves to the bottom.
- **Projects:** as many as you like, separate for each server and world.
- **Note on your screen:** on paper or plain, left or right, or not at all.
- **Counts what is packed:** items in shulker boxes and bundles you carry are found too.
- **Three looks:** light book, dark book, or the textures of your resource pack.
- **Languages:** English and German.

| Dark design | Settings |
| --- | --- |
| ![The shopping list in the dark design](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/dark.png) | ![The settings, with a preview of the note](https://raw.githubusercontent.com/tinyoverflow/minecraft-mod-buildbook/main/gallery/settings.png) |

## Good to know

- Buildbook shows you where every block goes, but it never places one for you.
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

All settings are in the book, behind the last tab. You choose how the note looks, what of a schematic can be seen, how wrong blocks are marked, when the last blocks light up, and if the view flies while you place something. There you also choose between the light book, the dark book and the look of your resource pack. All keys can be changed in Minecraft's own controls menu.

## Requirements

- Minecraft 26.3 with [Fabric Loader](https://fabricmc.net/use/)
- [Fabric API](https://modrinth.com/mod/fabric-api)

Buildbook is built with [Bookbinder](https://github.com/tinyoverflow/minecraft-mod-bookbinder), which is already included.

## Your data

Everything stays on your computer. Buildbook sends nothing to anyone. Your projects are saved in the `buildbook` folder of your game directory, and your schematics in the folder `schematics`, the same one that Litematica uses.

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
