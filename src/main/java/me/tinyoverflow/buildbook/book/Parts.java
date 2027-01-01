package me.tinyoverflow.buildbook.book;

import java.util.function.Consumer;
import me.tinyoverflow.bookbinder.api.xml.Attribute;
import me.tinyoverflow.bookbinder.api.xml.Element;
import me.tinyoverflow.bookbinder.api.xml.Elements;
import me.tinyoverflow.buildbook.Buildbook;
import me.tinyoverflow.buildbook.core.Project;
import me.tinyoverflow.buildbook.preview.SchematicModel;
import net.minecraft.world.item.Item;

/** The parts of the pages that only this mod has. In the files they are called {@code <my:legend/>} and so on. */
public final class Parts {
    private Parts() {}

    public static void register() {
        Attribute project = Attribute.value("Project", "The Project.").required();
        add("project_title", Element.widget("The name of the active project. A click shows the others.", a -> new ProjectTitle()));
        add("add_item", Element.widget("A plus that opens all items.", a -> {
            Consumer<Object> added = a.action("Added");
            return new AddButton(() -> (Project) a.value("Project").get(), added::accept);
        }).with(project, Attribute.command("Added", "Gets the chosen item.").passes(Item.class).required()));
        add("project_icon", Element.widget("The icon of a project. A click changes it.", a -> new IconChoice(() -> (Project) a.value("Project").get())).with(project));
        add("site_button", Element.widget("Chooses where a project is built.", a -> new SiteButton(() -> (Project) a.value("Project").get())).with(project));
        add("save_button", Element.widget("Makes a schematic of something in the world.", a -> new SaveButton()));
        add("import_button", Element.widget("Adds schematics from outside of the game.", a -> new ImportButton((SchematicsPage) a.value("Page").get())).with(Attribute.value("Page", "The SchematicsPage.").required()));
        add("move_button", Element.widget("Puts a schematic into another folder.", a -> SchematicsPage.moveButton((SchematicsPage) a.value("Page").get())).with(Attribute.value("Page", "The SchematicsPage.").required()));
        add("schematic_view", Element.widget("A schematic in 3D. The player can turn it and zoom in.", a -> new SchematicView(() -> (SchematicModel) a.value("Model").get(), a.text("Text"), a.decimal("Turn")))
            .with(Attribute.value("Model", "The SchematicModel, or null.").required(), Attribute.text("Text", "Shown without a model.").required(), Attribute.decimal("Turn", "From where a new model is seen first, in degrees. 0 is the south, 90 the west.").required()));
        add("project_row", Element.widget("A project in a list.", a -> new ProjectRow((Project) a.value("Project").get(), a.text("Query"))).with(project, Attribute.text("Query", "What was searched for.")));
        add("material_row", Element.widget("A material in a list.", a -> new MaterialRow((MaterialEntry) a.value("Material").get(), a.text("Query")))
            .with(Attribute.value("Material", "The MaterialEntry.").required(), Attribute.text("Query", "What was searched for.")));
        add("legend", Element.widget("What the colors of the bars mean, with their amounts.", a -> new Legend(a.value("Of"))).with(Attribute.value("Of", "A Project or a MaterialEntry.").required()));
        add("height_row", Element.widget("How much of the schematic of a project can be seen, from the bottom.", a -> HeightRow.of(() -> (Project) a.value("Project").get())).with(project));
        add("containers", Element.widget("Where an item is stored. Empty without Stashbook.", a -> new Containers(a.item("Item"))).with(Attribute.item("Item", "The item.").required()));
        add("exclude", Element.widget("Takes a material out of a schematic, or brings it back. Visible while the mouse is above the entry.", a -> new ExcludeButton(a.flag("Excluded"), a.command("Click")))
            .with(Attribute.flag("Excluded", "Whether it is taken out.").required(), Attribute.command("Click", "Called for both.").required()));
        add("remove", Element.widget("Removes something after a question.", a -> new RemoveButton(a.text("Tooltip"), a.text("Question"), a.text("Explanation"), a.text("Confirm"), a.command("Click"), a.flag("Enabled"), a.flag("Small").getAsBoolean()))
            .with(Attribute.text("Tooltip", "What it does.").required(), Attribute.text("Question", "The heading of the note.").required(), Attribute.text("Explanation", "What will happen."), Attribute.text("Confirm", "The button on the note.").required(),
                Attribute.command("Click", "Called after the player has confirmed.").required(), Attribute.flag("Enabled", "Whether it can be clicked.").fallback("True"), Attribute.flag("Small", "Only a cross, visible while the mouse is above the entry.").fallback("False")));
    }

    private static void add(String name, Element element) {
        Elements.register(Buildbook.id(name), element);
    }
}
