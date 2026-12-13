package eu.cronmoth.createentityaddon.rendering;

import de.bluecolored.bluemap.core.map.BmMap;
import de.bluecolored.bluemap.core.map.hires.HiresModelManager;
import de.bluecolored.bluemap.core.map.hires.HiresModelRenderer;
import de.bluecolored.bluemap.core.map.hires.RenderSettings;

import java.lang.reflect.Field;
import java.util.function.Function;

public final class RendererOverride {

    private RendererOverride() {}

    public static HiresModelRenderer current(BmMap map) throws ReflectiveOperationException {
        Field managerRenderer = HiresModelManager.class.getDeclaredField("renderer");
        managerRenderer.setAccessible(true);
        return (HiresModelRenderer) managerRenderer.get(map.getHiresModelManager());
    }

    public static HiresModelRenderer install(BmMap map, Function<RenderSettings, HiresModelRenderer> factory)
            throws ReflectiveOperationException {
        Field managerRenderer = HiresModelManager.class.getDeclaredField("renderer");
        managerRenderer.setAccessible(true);
        HiresModelRenderer previous = (HiresModelRenderer) managerRenderer.get(map.getHiresModelManager());

        Field settingsField = HiresModelRenderer.class.getDeclaredField("renderSettings");
        settingsField.setAccessible(true);
        RenderSettings renderSettings = (RenderSettings) settingsField.get(previous);

        managerRenderer.set(map.getHiresModelManager(), factory.apply(renderSettings));
        return previous;
    }
}
