package eu.cronmoth.createentityaddon.rendering.sublevel;

import de.bluecolored.bluemap.core.map.BmMap;
import de.bluecolored.bluemap.core.map.hires.HiresModelRenderer;
import eu.cronmoth.createentityaddon.AddonLog;
import eu.cronmoth.createentityaddon.rendering.RendererOverride;

public class SubLevelInstaller {

    private SubLevelInstaller() {}

    public static void install(BmMap map) throws ReflectiveOperationException {
        if (RendererOverride.current(map) instanceof SubLevelHiresModelRenderer) return; // already installed
        RendererOverride.install(map, renderSettings ->
                new SubLevelHiresModelRenderer(map.getResourcePack(), map.getTextureGallery(), renderSettings));
        AddonLog.info("sub-level rendering enabled for map '" + map.getId() + "'");
    }
}
