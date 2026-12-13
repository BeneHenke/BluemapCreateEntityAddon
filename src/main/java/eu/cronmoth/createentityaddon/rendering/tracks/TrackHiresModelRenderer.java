package eu.cronmoth.createentityaddon.rendering.tracks;

import com.flowpowered.math.vector.Vector3i;
import de.bluecolored.bluemap.core.map.TextureGallery;
import de.bluecolored.bluemap.core.map.TileMetaConsumer;
import de.bluecolored.bluemap.core.map.hires.HiresModelRenderer;
import de.bluecolored.bluemap.core.map.hires.MaxCapacityReachedException;
import de.bluecolored.bluemap.core.map.hires.RenderSettings;
import de.bluecolored.bluemap.core.map.hires.TileModel;
import de.bluecolored.bluemap.core.resources.pack.resourcepack.ResourcePack;
import de.bluecolored.bluemap.core.world.World;
import eu.cronmoth.createentityaddon.AddonLog;

public class TrackHiresModelRenderer extends HiresModelRenderer {

    private final HiresModelRenderer delegate;
    private final TrackCurveTileClipper clipper;

    public TrackHiresModelRenderer(HiresModelRenderer delegate, ResourcePack resourcePack, TextureGallery textureGallery, RenderSettings renderSettings) {
        super(resourcePack, textureGallery, renderSettings);
        this.delegate = delegate;
        this.clipper = new TrackCurveTileClipper(resourcePack, textureGallery, renderSettings);
    }

    @Override
    public void render(World world, Vector3i modelMin, Vector3i modelMax, TileModel tileModel, TileMetaConsumer tileMetaConsumer) {
        clipper.beginTile(modelMin, modelMax);
        try {
            delegate.render(world, modelMin, modelMax, tileModel, tileMetaConsumer);
            clipper.renderForeignTrackCurves(world, modelMin, modelMax, tileModel);
        } catch (MaxCapacityReachedException ex) {
            AddonLog.warnOnce("max-capacity-reached",
                    "one or more map-tiles are too complex to be completed (@~ %s to %s): %s".formatted(modelMin, modelMax, ex));
        } finally {
            clipper.endTile();
        }
    }
}
