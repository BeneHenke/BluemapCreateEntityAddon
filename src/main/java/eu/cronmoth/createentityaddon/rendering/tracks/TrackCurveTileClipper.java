package eu.cronmoth.createentityaddon.rendering.tracks;

import com.flowpowered.math.vector.Vector3i;
import de.bluecolored.bluemap.core.map.TextureGallery;
import de.bluecolored.bluemap.core.map.hires.RenderSettings;
import de.bluecolored.bluemap.core.map.hires.TileModel;
import de.bluecolored.bluemap.core.map.hires.TileModelView;
import de.bluecolored.bluemap.core.resources.pack.resourcepack.ResourcePack;
import de.bluecolored.bluemap.core.resources.pack.resourcepack.blockstate.Variant;
import de.bluecolored.bluemap.core.world.Chunk;
import de.bluecolored.bluemap.core.world.World;
import de.bluecolored.bluemap.core.world.block.Block;
import de.bluecolored.bluemap.core.world.block.ExtendedBlock;
import eu.cronmoth.createentityaddon.rendering.tracks.entitymodel.TrackEntity;

import java.util.ArrayList;
import java.util.List;

public class TrackCurveTileClipper {

    private final ResourcePack resourcePack;
    private final RenderSettings renderSettings;
    private final ThreadLocal<TrackRenderer> trackRenderer;

    public TrackCurveTileClipper(ResourcePack resourcePack, TextureGallery textureGallery, RenderSettings renderSettings) {
        this.resourcePack = resourcePack;
        this.renderSettings = renderSettings;
        this.trackRenderer = ThreadLocal.withInitial(() -> new TrackRenderer(resourcePack, textureGallery, renderSettings));
    }
    public void beginTile(Vector3i modelMin, Vector3i modelMax) {
        TrackRenderer.TILE_BOUNDS.set(new int[]{modelMin.getX(), modelMin.getZ(), modelMax.getX(), modelMax.getZ()});
    }

    public void endTile() {
        TrackRenderer.TILE_BOUNDS.remove();
    }

    /**
     * Draws the pieces of bezier track connections that run through this tile but belong to a
     * track block outside it. The vanilla render only meets the blocks inside the tile, and with
     * {@link TrackRenderer#TILE_BOUNDS} set those draw just their in-tile pieces, so every tile
     * looks for owner blocks within {@link TrackRenderer#MAX_CONNECTION_REACH} of its edges.
     */
    public void renderForeignTrackCurves(World world, Vector3i modelMin, Vector3i modelMax, TileModel tileModel) {
        int reach = TrackRenderer.MAX_CONNECTION_REACH;
        int minX = modelMin.getX(), minZ = modelMin.getZ(), maxX = modelMax.getX(), maxZ = modelMax.getZ();
        List<TrackEntity> tracks = new ArrayList<>();
        for (int cx = (minX - reach) >> 4; cx <= (maxX + reach) >> 4; cx++) {
            for (int cz = (minZ - reach) >> 4; cz <= (maxZ + reach) >> 4; cz++) {
                Chunk chunk = world.getChunk(cx, cz);
                chunk.iterateBlockEntities(be -> {
                    if (!(be instanceof TrackEntity track)) return;
                    if (track.getConnections() == null || track.getConnections().isEmpty()) return;
                    int x = track.getX(), z = track.getZ();
                    if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) return; // drawn by super.render
                    if (x < minX - reach || x > maxX + reach || z < minZ - reach || z > maxZ + reach) return;
                    tracks.add(track);
                });
            }
        }
        if (tracks.isEmpty()) return;

        TrackRenderer renderer = trackRenderer.get();
        TileModelView view = new TileModelView(tileModel);
        // Sparse owners can share the same low three bits on every axis. BlockNeighborhood.set
        // would then keep the previous owner (or the initial origin) and skip a curve.
        ExtendedBlock block = new ExtendedBlock(new Block(world, 0, 0, 0), resourcePack, renderSettings, world.getDimensionType());
        List<Variant> variants = new ArrayList<>();
        for (TrackEntity track : tracks) {
            int x = track.getX(), y = track.getY(), z = track.getZ();
            block.set(x, y, z);
            var blockState = resourcePack.getBlockStates().get(block.getBlockState().getId());
            if (blockState == null) continue;
            variants.clear();
            blockState.forEach(block.getBlockState(), x, y, z, variants::add);
            Variant variant = variants.stream()
                    .filter(v -> v.getRenderer() == TrackRenderer.TYPE)
                    .findFirst().orElse(null);
            if (variant == null) continue;

            // ObjMeshRenderer.emit re-initializes the view per mesh: restore the start so the
            // translate below moves every emitted piece, not just the last one
            int start = tileModel.size();
            view.initialize(start);
            renderer.renderCurves(block, variant, view);
            view.initialize(start);
            view.translate(x - minX, y, z - minZ);
        }
    }
}
