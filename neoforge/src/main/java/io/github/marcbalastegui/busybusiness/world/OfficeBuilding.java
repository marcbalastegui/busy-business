package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.mixin.TemplatePoolAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

import java.util.List;

/**
 * The village office (DESIGN.md 4.11, decided by Marc on 13 Dec): one building with the agency's, the town hall's
 * and the bank's desks, and a clerk, a mayor and a banker inside. One version for every village type.
 * <p>
 * It is added to the vanilla villages' house pools when the server starts. A village picks its houses at random,
 * so on its own the office could come up twice or not at all; {@code mixin.JigsawPlacerMixin} makes a village try
 * it first at each house plot until it is placed, and never twice. The template is made by
 * {@code tools/office_building.py}.
 */
public final class OfficeBuilding {
    private OfficeBuilding() {}

    public static final ResourceLocation TEMPLATE =
            ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "village/office");

    /** The village types whose houses pool gets the office (zombie villages do not). */
    private static final List<String> VILLAGES = List.of("plains", "desert", "savanna", "taiga", "snowy");

    /** The office as a piece of a village: one object, so the jigsaw can tell it apart from the houses. */
    public static final StructurePoolElement ELEMENT =
            StructurePoolElement.legacy(TEMPLATE.toString()).apply(StructureTemplatePool.Projection.RIGID);

    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        addToVillages(event.getServer().registryAccess());
    }

    /** Puts the office in each village type's houses pool, once. */
    public static void addToVillages(RegistryAccess access) {
        Registry<StructureTemplatePool> pools = access.registryOrThrow(Registries.TEMPLATE_POOL);
        for (String type : VILLAGES) {
            StructureTemplatePool pool = pools.get(ResourceLocation.withDefaultNamespace("village/" + type + "/houses"));
            if (pool == null) continue;
            var templates = ((TemplatePoolAccess) pool).busybusiness$templates();
            if (!templates.contains(ELEMENT)) templates.add(ELEMENT);
        }
    }

    public static boolean isOffice(StructurePoolElement element) {
        return element == ELEMENT;
    }
}
