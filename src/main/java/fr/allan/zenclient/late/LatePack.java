package fr.allan.zenclient.late;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import org.slf4j.Logger;

/** The injected ZenClient jar as a resource pack. */
final class LatePack {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static FileSystem jar;

    private LatePack() {
    }

    static synchronized PackResources resources() {
        String path = System.getProperty("zenclient.late.jar");
        if (path == null) {
            return null;
        }

        try {
            if (jar == null || !jar.isOpen()) {
                jar = FileSystems.newFileSystem(Path.of(path));
            }

            return new PathPackResources(new PackLocationInfo("zenclient-late", Component.literal("ZenClient"), PackSource.BUILT_IN, Optional.empty()), jar.getPath("/"));
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[ZenClient] could not open its resources", e);
            return null;
        }
    }
}
