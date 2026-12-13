package eu.cronmoth.createentityaddon.rendering.tracks;

import com.flowpowered.math.vector.Vector3i;
import de.bluecolored.bluemap.core.map.TextureGallery;
import de.bluecolored.bluemap.core.map.TileMetaConsumer;
import de.bluecolored.bluemap.core.map.hires.RenderPass;
import de.bluecolored.bluemap.core.map.hires.RenderPassType;
import de.bluecolored.bluemap.core.map.hires.RenderSettings;
import de.bluecolored.bluemap.core.map.hires.TileModelView;
import de.bluecolored.bluemap.core.resources.pack.resourcepack.ResourcePack;
import de.bluecolored.bluemap.core.util.Key;
import de.bluecolored.bluemap.core.world.World;

/**
 * Render pass that draws the pieces of bezier track connections running through a tile whose
 * owner track block lies outside it. Registered in {@link RenderPassType#REGISTRY}, which BlueMap
 * runs for every tile after the block and entity passes; the in-tile pieces of each connection are
 * drawn by the normal block pass via {@link TrackRenderer}. This is the RenderPass equivalent of
 * the {@code TrackHiresModelRenderer} layer used on BlueMap 5.7-5.15.
 */
public class TrackCurveRenderPass implements RenderPass {

    public static final RenderPassType TYPE = new RenderPassType.Impl(
            new Key("createentityaddon", "track_curve_clip"),
            TrackCurveRenderPass::new
    );

    private final TrackCurveTileClipper clipper;

    public TrackCurveRenderPass(ResourcePack resourcePack, TextureGallery textureGallery, RenderSettings renderSettings) {
        this.clipper = new TrackCurveTileClipper(resourcePack, textureGallery, renderSettings);
    }

    @Override
    public void render(World world, Vector3i modelMin, Vector3i modelMax, Vector3i modelAnchor, TileModelView tileModel, TileMetaConsumer tileMetaConsumer) {
        clipper.beginTile(modelMin, modelMax);
        try {
            clipper.renderForeignTrackCurves(world, modelMin, modelMax, tileModel.getTileModel());
        } finally {
            clipper.endTile();
        }
    }
}
