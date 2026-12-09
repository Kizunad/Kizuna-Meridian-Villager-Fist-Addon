package dev.kizuna.meridian.villager.verification;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueCatalog;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueDefinition;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueEffect;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 正式包的伤害类型、伤害标签、打桩目标标签和语言条目逐项对上目录；所有 JSON 都能解析。 */
public final class VillagerFistResourcesTest {
    private static final String DATA = "data/" + VillagerFistContent.NAMESPACE + "/";
    private static final String ASSETS = "assets/" + VillagerFistContent.NAMESPACE + "/";
    private static final String PREFIX = VillagerFistContent.NAMESPACE + ":";
    private static final List<String> LANGUAGES = List.of("zh_cn", "en_us");
    /** 拳掌伤害都进钝击、近战标签，落点和出手侧逐项验证。 */
    private static final List<String> STRIKE_TAGS = List.of("kind/blunt", "melee");
    private static final String TWO_HANDED_TAG = "two_handed";
    private static final String OFF_HAND_TAG = "off_hand";
    private static final String TORSO_TAG = "aim/torso";
    private static final String INCH_TYPE = PREFIX + "inch_power";
    private static final String LOCK_TYPE = PREFIX + "joint_lock";
    private static final String BOTH_ARMS_TYPE = PREFIX + "fist_both_torso";
    private static final String REAR_ARM_TYPE = PREFIX + "fist_rear_torso";
    private static final String UPPERCUT_TYPE = PREFIX + "fist_uppercut";
    private static final String HEAD_NECK_TAG = "aim/head_neck";
    /** 背摔落地和一靠：双手、打躯干。 */
    private static final String THROW_TYPE = PREFIX + "throw";
    private static final Set<String> UNTHROWABLE = Set.of("minecraft:iron_golem", "minecraft:ravager",
            "minecraft:warden", "minecraft:wither", "minecraft:ender_dragon", "minecraft:elder_guardian",
            "minecraft:creaking");
    private static final Set<String> DRILL_BLOCKS = Set.of(PREFIX + "wooden_dummy", "#minecraft:logs",
            "minecraft:hay_block");
    private static final Set<String> DRILL_ENTITIES = Set.of("minecraft:armor_stand", "minecraft:mannequin",
            "meridian_humanoid_dummy:dummy");

    @Test
    public void everyJsonFileParses() throws IOException {
        // 数据包和资源包里每个 JSON 都是对象，打包前就把手误挡住。
        List<Path> files;
        try (Stream<Path> walk = Files.walk(VillagerFistContent.fabricResources())) {
            files = walk.filter(path -> path.toString().endsWith(".json")).toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            assertTrue(file.toString(), parsed.isJsonObject());
        }
    }

    @Test
    public void catalogDamageTypesAreRegisteredAndTagged() throws IOException {
        // 撩天打头颈，其余落点保持原有分组；旧双手躯干类型继续注册并保留标签。
        // 缠腕点名打前臂，所以不进任何 aim 标签；寸劲用前手，进 off_hand。
        Set<String> used = damageTypes(VillagerFistContent.catalog());
        assertEquals(Set.of(REAR_ARM_TYPE, UPPERCUT_TYPE, THROW_TYPE, INCH_TYPE, LOCK_TYPE), used);
        Set<String> registered = new TreeSet<>(used);
        registered.add(BOTH_ARMS_TYPE);
        for (String type : registered) {
            assertTrue(type, Files.isRegularFile(resource(DATA + "damage_type/" + local(type) + ".json")));
            for (String tag : STRIKE_TAGS) {
                assertTrue(type + " 的 " + tag, damageTag(tag).contains(type));
            }
        }
        assertEquals(Set.of(REAR_ARM_TYPE, BOTH_ARMS_TYPE, THROW_TYPE, INCH_TYPE), damageTag(TORSO_TAG));
        assertEquals(Set.of(UPPERCUT_TYPE), damageTag(HEAD_NECK_TAG));
        assertEquals(Set.of(BOTH_ARMS_TYPE, UPPERCUT_TYPE, THROW_TYPE, LOCK_TYPE), damageTag(TWO_HANDED_TAG));
        assertEquals(Set.of(INCH_TYPE), damageTag(OFF_HAND_TAG));
        assertEquals(json(DATA + "damage_type/" + local(BOTH_ARMS_TYPE) + ".json"),
                json(DATA + "damage_type/" + local(UPPERCUT_TYPE) + ".json"));
    }

    @Test
    public void vanillaDamageTagsOnlyAppendTheTypesThatNeedThem() throws IOException {
        // 原版标签都是追加（replace=false）。背摔落地、寸劲、缠腕不要原版受伤击退；
        // 缠腕两下拧隔不到一秒，要越过无敌帧；拿的是手腕，举着盾也照样拧。
        assertEquals(Set.of(THROW_TYPE, INCH_TYPE, LOCK_TYPE), appended("no_knockback"));
        assertEquals(Set.of(LOCK_TYPE), appended("bypasses_cooldown"));
        assertEquals(Set.of(LOCK_TYPE), appended("bypasses_shield"));
        try (Stream<Path> files = Files.walk(resource("data/minecraft/tags/damage_type"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonObject tag = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                Set<String> members = values(tag);
                assertEquals(file.toString(), members.contains(BOTH_ARMS_TYPE), members.contains(UPPERCUT_TYPE));
            }
        }
    }

    private static Set<String> appended(String vanillaTag) throws IOException {
        // 读本仓往原版伤害标签里追加的值，顺带确认没有整个替换掉原版标签。
        JsonObject tag = json("data/minecraft/tags/damage_type/" + vanillaTag + ".json");
        assertFalse(vanillaTag, tag.get("replace").getAsBoolean());
        return values(tag);
    }

    @Test
    public void unthrowableTagListsTheHeavyMobsFromTheSpec() throws IOException {
        // 摔不动的默认名单：铁傀儡、劫掠兽、监守者、凋灵、末影龙、远古守卫者、嘎枝。
        assertEquals(UNTHROWABLE, tagValues(DATA + "tags/entity_type/unthrowable.json"));
    }

    @Test
    public void drillTargetTagsListThePostsFromTheSpec() throws IOException {
        // 方块桩：木人桩、原木、草垛；实体桩：盔甲架、玩家模型、训练假人。
        assertEquals(DRILL_BLOCKS, tagValues(DATA + "tags/block/drill_targets.json"));
        assertEquals(DRILL_ENTITIES, tagValues(DATA + "tags/entity_type/drill_targets.json"));
    }

    @Test
    public void namesAndNotesCoverTheCatalogInEveryLanguage() throws IOException {
        // 书、卷、式名和每式卷轴补充说明在中英语言包里都有，两份语言包的键完全一致。
        TechniqueCatalog catalog = VillagerFistContent.catalog();
        Set<String> keys = new TreeSet<>();
        catalog.getBooksList().forEach(book -> keys.add("book." + translationPath(book.getId())));
        catalog.getVolumesList().forEach(volume -> keys.add("volume." + translationPath(volume.getId())));
        for (TechniqueDefinition definition : catalog.getDefinitionsList()) {
            keys.add("technique." + translationPath(definition.getId()));
            keys.add("technique." + translationPath(definition.getId()) + ".note");
        }
        Set<String> chinese = language(LANGUAGES.getFirst()).keySet();
        for (String language : LANGUAGES) {
            Set<String> present = language(language).keySet();
            assertTrue(language, present.containsAll(keys));
            assertEquals(language, chinese, present);
        }
    }

    private static Set<String> damageTypes(TechniqueCatalog catalog) {
        // 收集肢击、一靠、背摔落地引用的伤害类型。
        return catalog.getDefinitionsList().stream()
                .flatMap(definition -> definition.getEffectsList().stream())
                .map(VillagerFistResourcesTest::damageType)
                .filter(type -> !type.isEmpty())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String damageType(TechniqueEffect effect) {
        // 不带伤害的效果返回空串。
        return switch (effect.getOperationCase()) {
            case LIMB_STRIKE -> effect.getLimbStrike().getDamageTypeId();
            case GRAPPLE -> effect.getGrapple().getLean().getDamageTypeId();
            case THROW -> effect.getThrow().getDamageTypeId();
            default -> "";
        };
    }

    private static Set<String> damageTag(String tag) throws IOException {
        // Damage 的伤害标签在 meridian 命名空间下，本仓只追加不替换。
        JsonObject json = json("data/meridian/tags/damage_type/" + tag + ".json");
        assertFalse(tag, json.get("replace").getAsBoolean());
        return values(json);
    }

    private static Set<String> tagValues(String path) throws IOException {
        // 读一个标签文件的条目。
        return values(json(path));
    }

    private static Set<String> values(JsonObject tag) {
        // 标签条目是字符串数组。
        Set<String> values = new TreeSet<>();
        tag.getAsJsonArray("values").forEach(element -> values.add(element.getAsString()));
        return values;
    }

    @Test
    public void fistMasterSellsTheOuterAtNoviceAndPassesTheInnerAtJourneyman() throws IOException {
        // 走查 4M（12-04）：上卷在拳师新手那一级就买得到，收铜钱（新人开局只有铜钱）；中卷熟手（三级）才传，收碎银。
        // 每一级的抽样数等于那一级的条目数，卷轴这一条一定在。
        assertTrade(1, "copper_outer_scroll", PREFIX + "outer_scroll", "meridian_currency:copper_cash", 60);
        assertTrade(3, "silver_inner_scroll", PREFIX + "inner_scroll", "meridian_currency:silver_fragment", 3);
    }

    private static void assertTrade(int level, String name, String gives, String wants, int count) throws IOException {
        String id = PREFIX + "fist_master/" + level + "/" + name;
        JsonObject tag = json(DATA + "tags/villager_trade/fist_master/level_" + level + ".json");
        List<String> values = tag.getAsJsonArray("values").asList().stream().map(JsonElement::getAsString).toList();
        assertTrue(id + " 不在第 " + level + " 级", values.contains(id));
        JsonObject set = json(DATA + "trade_set/fist_master/level_" + level + ".json");
        assertEquals("第 " + level + " 级要全摆出来", values.size(), set.get("amount").getAsDouble(), 0);
        JsonObject trade = json(DATA + "villager_trade/fist_master/" + level + "/" + name + ".json");
        assertEquals(gives, trade.getAsJsonObject("gives").get("id").getAsString());
        assertEquals(wants, trade.getAsJsonObject("wants").get("id").getAsString());
        assertEquals(count, trade.getAsJsonObject("wants").get("count").getAsInt());
    }

    private static JsonObject language(String language) throws IOException {
        // 语言包路径固定在本仓 assets 下。
        return json(ASSETS + "lang/" + language + ".json");
    }

    private static JsonObject json(String path) throws IOException {
        // 按资源根下的相对路径读 JSON 对象。
        return JsonParser.parseString(Files.readString(resource(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static Path resource(String path) {
        // 资源都从 fabric 模块源目录取。
        return VillagerFistContent.fabricResources().resolve(path);
    }

    private static String local(String id) {
        // 去掉本仓命名空间前缀。
        return id.substring(PREFIX.length());
    }

    private static String translationPath(String id) {
        // 语言键把 ID 的冒号和斜杠换成点。
        return id.replace(':', '.').replace('/', '.');
    }
}
