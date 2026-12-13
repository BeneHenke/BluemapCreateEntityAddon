package eu.cronmoth.createentityaddon.rendering.tracks;

import de.bluecolored.bluemap.core.map.BmMap;
import de.bluecolored.bluemap.core.map.hires.HiresModelRenderer;
import eu.cronmoth.createentityaddon.AddonLog;
import eu.cronmoth.createentityaddon.rendering.RendererOverride;

/**
 * Installs the {@link TrackHiresModelRenderer} layer over the map's current hires renderer
 * (which may be the sub-level renderer). Keeps the track tile-clipping out of the sub-level code.
 */
public final class TrackClipInstaller {

    private TrackClipInstaller() {}

    public static void install(BmMap map) throws ReflectiveOperationException {
        HiresModelRenderer current = RendererOverride.current(map);
        if (current instanceof TrackHiresModelRenderer) return; // already installed
        RendererOverride.install(map, renderSettings ->
                new TrackHiresModelRenderer(current, map.getResourcePack(), map.getTextureGallery(), renderSettings));
        AddonLog.info("track curve tile-clipping enabled for map '" + map.getId() + "'");
    }
}
