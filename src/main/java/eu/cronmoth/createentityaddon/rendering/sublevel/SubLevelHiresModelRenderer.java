package eu.cronmoth.createentityaddon.rendering.sublevel;

import com.flowpowered.math.vector.Vector3i;
import de.bluecolored.bluemap.core.map.TextureGallery;
import de.bluecolored.bluemap.core.map.TileMetaConsumer;
import de.bluecolored.bluemap.core.map.hires.*;
import de.bluecolored.bluemap.core.map.hires.block.BlockStateModelRenderer;
import de.bluecolored.bluemap.core.resources.pack.resourcepack.ResourcePack;
import de.bluecolored.bluemap.core.resources.pack.resourcepack.blockstate.Variant;
import de.bluecolored.bluemap.core.util.math.Color;
import de.bluecolored.bluemap.core.util.math.MatrixM4f;
import de.bluecolored.bluemap.core.world.Chunk;
import de.bluecolored.bluemap.core.world.World;
import de.bluecolored.bluemap.core.world.block.Block;
import de.bluecolored.bluemap.core.world.block.BlockNeighborhood;
import de.bluecolored.bluemap.core.world.block.ExtendedBlock;
import de.bluecolored.bluemap.core.world.mca.MCAWorld;
import eu.cronmoth.createentityaddon.AddonLog;
import eu.cronmoth.createentityaddon.CreateEntityAddon;
import eu.cronmoth.createentityaddon.rendering.contraptions.ContraptionEntityRenderer;
import eu.cronmoth.createentityaddon.rendering.tracks.TrackRenderer;
import eu.cronmoth.createentityaddon.rendering.tracks.entitymodel.TrackEntity;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Renders the vanilla tile and then adds every Sable sub-level whose world position lies
 * inside the tile. Installed over the map's own renderer by {@link SubLevelInstaller}.
 */
public class SubLevelHiresModelRenderer extends HiresModelRenderer {

    private final ResourcePack resourcePack;
    private final RenderSettings renderSettings;
    private final ThreadLocal<BlockStateModelRenderer> blockRenderer;
    private final ContraptionEntityRenderer contraptionRenderer;
    private final ThreadLocal<TrackRenderer> trackRenderer;

    public SubLevelHiresModelRenderer(ResourcePack resourcePack, TextureGallery textureGallery, RenderSettings renderSettings) {
        super(resourcePack, textureGallery, renderSettings);
        this.resourcePack = resourcePack;
        this.renderSettings = renderSettings;
        this.blockRenderer = ThreadLocal.withInitial(() -> new BlockStateModelRenderer(resourcePack, textureGallery, renderSettings));
        this.contraptionRenderer = new ContraptionEntityRenderer(resourcePack, textureGallery, renderSettings);
        this.trackRenderer = ThreadLocal.withInitial(() -> new TrackRenderer(resourcePack, textureGallery, renderSettings));
    }

    @Override
    public void render(World world, Vector3i modelMin, Vector3i modelMax, TileModel tileModel, TileMetaConsumer tileMetaConsumer) {
        TrackRenderer.TILE_BOUNDS.set(new int[]{modelMin.getX(), modelMin.getZ(), modelMax.getX(), modelMax.getZ()});
        try {
            super.render(world, modelMin, modelMax, tileModel, tileMetaConsumer);
            renderForeignTrackCurves(world, modelMin, modelMax, tileModel);
        } catch (MaxCapacityReachedException ex) {
            AddonLog.warnOnce("max-capacity-reached",
                    "one or more map-tiles are too complex to be completed (@~ %s to %s): %s".formatted(modelMin, modelMax, ex));
        } finally {
            TrackRenderer.TILE_BOUNDS.remove();
        }
        if (!(world instanceof MCAWorld mcaWorld)) return;

        List<SubLevelData> ships = SubLevelStore.get(
                mcaWorld.getDimensionFolder().resolve("sublevels"), world.getDimensionType().getMinY());
        if (ships.isEmpty()) return;

        try {
            boolean bakeIntoMap = CreateEntityAddon.config == null
                    || CreateEntityAddon.config.isBakeSableSublevelsIntoMap();

            for (SubLevelData ship : ships) {

                if (!bakeIntoMap) {
                    ArrayTileModel arrayTileModel = new ArrayTileModel(100);
                    TileModelView tileModelView = new TileModelView(arrayTileModel);
                    tileModel = tileModelView.getTileModel();
                }

                int x = (int) Math.floor(ship.position[0]);
                int z = (int) Math.floor(ship.position[2]);
                if (x < modelMin.getX() || x > modelMax.getX() || z < modelMin.getZ() || z > modelMax.getZ()) continue;
                renderShip(world, ship, new Vector3i(modelMin.getX(), 0, modelMin.getZ()), new TileModelView(tileModel), bakeIntoMap);

                if (!bakeIntoMap) {
                    String workingDir = System.getProperty("user.dir");
                    Path dir = Path.of(workingDir, CreateEntityAddon.config.getSublevelsDirectory());
                    Path filePath = dir.resolve("sublevel_" + ship.uuid + ".prbm");
                    try {
                        Files.createDirectories(filePath.getParent());
                        try (OutputStream outputStream = new FileOutputStream(filePath.toFile())) {
                            new PRBMWriter(outputStream).write((ArrayTileModel) tileModel);
                        }
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            if (!bakeIntoMap) {
                cleanupStaleSublevelFiles(ships);
            }
        } catch (MaxCapacityReachedException ex) {
            AddonLog.warnOnce("max-capacity-reached",
                    "one or more map-tiles are too complex to be completed (@~ %s to %s): %s".formatted(modelMin, modelMax, ex));
        }
    }

    /**
     * Draws the pieces of bezier track connections that run through this tile but belong to a
     * track block outside it. {@code super.render} only meets the blocks inside the tile, and with
     * {@link TrackRenderer#TILE_BOUNDS} set those draw just their in-tile pieces, so every tile
     * looks for owner blocks within {@link TrackRenderer#MAX_CONNECTION_REACH} of its edges.
     */
    private void renderForeignTrackCurves(World world, Vector3i modelMin, Vector3i modelMax, TileModel tileModel) {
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
            var blockState = resourcePack.getBlockState(block.getBlockState());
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

    private void cleanupStaleSublevelFiles(List<SubLevelData> ships) {
        String workingDir = System.getProperty("user.dir");
        Path dir = Path.of(workingDir, CreateEntityAddon.config.getSublevelsDirectory());
        if (!Files.isDirectory(dir)) return;

        Set<String> expected = new HashSet<>();
        for (SubLevelData ship : ships) {
            expected.add("sublevel_" + ship.uuid + ".prbm");
        }

        try (Stream<Path> files = Files.list(dir)) {
            files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".prbm"))
                    .filter(p -> !expected.contains(p.getFileName().toString()))
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException e) {
                            AddonLog.warn("failed to delete stale sublevel file " + p);
                        }
                    });
        } catch (IOException e) {
            AddonLog.warn("failed to list sublevel directory " + dir);
        }
    }

    private void renderShip(World world, SubLevelData ship, Vector3i modelAnchor, TileModelView tileModel, boolean bakeTransform) {
        BlockStateModelRenderer renderer = blockRenderer.get();
        Color color = new Color();

        int wx = (int) Math.floor(ship.position[0]);
        int wy = (int) Math.floor(ship.position[1]);
        int wz = (int) Math.floor(ship.position[2]);

        int modelStart = tileModel.initialize().getStart();
        for (int i = 0; i < ship.blockCount(); i++) {
            int nx = wx + ship.xs[i], ny = wy + ship.ys[i], nz = wz + ship.zs[i];

            BlockNeighborhood block = new BlockNeighborhood(
                    new SubLevelBlock(ship, wx, wy, wz), resourcePack, renderSettings, world.getDimensionType());
            block.set(nx | 1, ny | 1, nz | 1);
            block.set(nx, ny, nz);

            tileModel.initialize();
            renderer.render(block, tileModel, color);
            tileModel.translate(ship.xs[i], ship.ys[i], ship.zs[i]);
        }

        // Render contraption entities (static Create contraptions inside the sub-level)
        for (SublevelContraption sc : ship.contraptions) {
            tileModel.initialize();
            BlockNeighborhood neighborhood = new BlockNeighborhood(
                    new SubLevelBlock(ship, wx, wy, wz), resourcePack, renderSettings, world.getDimensionType());
            neighborhood.set(wx + sc.localX, wy + sc.localY, wz + sc.localZ);
            contraptionRenderer.render(sc.entity, neighborhood, null, tileModel);
            tileModel.translate(sc.localX, sc.localY, sc.localZ);
        }

        tileModel.initialize(modelStart);

        MatrixM4f pose = new MatrixM4f().identity()
                .translate((float) (ship.baseX - ship.pivot[0]), (float) (ship.baseY - ship.pivot[1]), (float) (ship.baseZ - ship.pivot[2]));
        if (bakeTransform) {
            pose.rotateByQuaternion((float) ship.orientation[0], (float) ship.orientation[1], (float) ship.orientation[2], (float) ship.orientation[3])
                .translate((float) (ship.position[0] - modelAnchor.getX()), (float) (ship.position[1] - modelAnchor.getY()), (float) (ship.position[2] - modelAnchor.getZ()));
        }
        tileModel.transform(pose);
    }
}
