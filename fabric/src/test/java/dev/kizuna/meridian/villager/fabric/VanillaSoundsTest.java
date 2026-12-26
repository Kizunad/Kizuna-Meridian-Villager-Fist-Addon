package dev.kizuna.meridian.villager.fabric;

import dev.kizuna.meridian.sounds.MeridianSounds;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueCatalog;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueEffect;
import dev.kizuna.meridian.technique.server.TechniqueCatalogManifest;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** 目录里的声音要么是原版事件（查原版注册表），要么是本仓 sounds.json 里登记的事件，要么是通用音效库的事件。 */
public final class VanillaSoundsTest {
    private static final String CATALOG = "data/meridian_villager/technique_catalog.txtpb";

    @BeforeClass
    public static void bootstrap() {
        // 原版声音注册表在引导时填好，不需要服务器实例。
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void everyCatalogSoundResolves() throws IOException {
        // 原版 ID 必须在注册表里；本仓命名空间的 ID 必须在 sounds.json 里有同名事件。
        Set<String> sounds = soundIds(catalog());
        assertFalse(sounds.isEmpty());
        String own = assets();
        for (String sound : sounds) {
            Identifier id = Identifier.parse(sound);
            if (id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) {
                assertTrue(sound, BuiltInRegistries.SOUND_EVENT.containsKey(id));
            } else if (id.getNamespace().equals(MeridianSounds.MOD_ID)) {
                assertTrue(sound, MeridianSounds.names().contains(id.getPath()));
            } else {
                assertEquals(sound, VillagerFistFabric.MOD_ID, id.getNamespace());
                assertTrue(sound, own.contains("\"" + id.getPath() + "\""));
            }
        }
    }

    private static String assets() throws IOException {
        // 客户端声音清单和测试一起在类路径上。
        String path = "assets/" + VillagerFistFabric.MOD_ID + "/sounds.json";
        try (InputStream stream = VanillaSoundsTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Set<String> soundIds(TechniqueCatalog catalog) {
        // 收集所有声音效果的事件 ID。
        return catalog.getDefinitionsList().stream()
                .flatMap(definition -> definition.getEffectsList().stream())
                .filter(TechniqueEffect::hasSound)
                .map(effect -> effect.getSound().getSoundId())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static TechniqueCatalog catalog() throws IOException {
        // 目录由 shared 的资源打进本模块，和正式发现用同一个解析器。
        try (InputStream stream = VanillaSoundsTest.class.getClassLoader().getResourceAsStream(CATALOG)) {
            assertNotNull(CATALOG, stream);
            byte[] bytes = stream.readNBytes(TechniqueCatalogManifest.MAX_BYTES + 1);
            String text = new String(bytes, StandardCharsets.UTF_8);
            return TechniqueCatalogManifest.parseText(VillagerFistFabric.MOD_ID + ":" + CATALOG, text);
        }
    }
}
