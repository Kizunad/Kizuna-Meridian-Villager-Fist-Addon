package dev.kizuna.meridian.villager.fabric;

import dev.kizuna.playeranimation.mobs.MobClipIndex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * 本仓按名字叫 PA-Mobs 播的动作和 PA 的剪辑表核对一遍：找不到剪辑时 PA-Mobs 只打一行 WARN，拳师就干站着，所以缺了要在这里报红。
 *
 * <p>调用名从本仓源码里扫，两种写法：
 * <ul>
 *   <li>打手势标签 {@code addTag(PREFIX + 常量)}：拳师是村民，播村民骨架版 {@code gesture_<名>_robed}；</li>
 *   <li>直接起播 {@code MobAnimationServer.play/repeat(实体, 常量)}：常量就是完整剪辑 ID。</li>
 * </ul>
 */
public class ClipCoverageTest {
    /** 源码目录由构建脚本传进来（测试的工作目录在 build 下）。 */
    private static final Path SOURCES = Path.of(System.getProperty("villagerfist.sources", "src/main/java"));
    /**
     * 已知还没有剪辑的名字：补上一个就删一条（补上了还留着，这里也报红）。名字 → 谁在做、哪一版补。
     * 拳师三个手势 PA c6aabd0 已合，眼下没有缺的。
     */
    private static final Map<String, String> PENDING = Map.of();
    private static final Pattern CONSTANT = Pattern.compile("static\\s+final\\s+String\\s+(\\w+)\\s*=\\s*\"([^\"]*)\"\\s*;");
    private static final Pattern GESTURE = Pattern.compile("addTag\\(\\s*PREFIX\\s*\\+\\s*([\\w.]+)\\s*\\)");
    private static final Pattern PLAY = Pattern.compile("MobAnimationServer\\.(?:play|repeat)\\(\\s*[^,]+,\\s*([\\w.]+|\"[^\"]*\")");
    private static final String ROBED = "_robed";

    @Test
    public void everyNamedClipExists() throws IOException {
        var clips = scan();
        assertTrue("没扫到拳师的手势和打桩动作，扫描规则坏了：" + clips.keySet(), clips.size() >= 4);
        var missing = new ArrayList<String>();
        clips.forEach((clip, where) -> {
            if (!MobClipIndex.has(clip) && !PENDING.containsKey(clip)) {
                missing.add(clip + "（" + where + "）");
            }
        });
        var stale = new TreeSet<String>();
        PENDING.keySet().stream().filter(MobClipIndex::has).forEach(stale::add);
        PENDING.keySet().stream().filter(clip -> !clips.containsKey(clip)).forEach(clip -> stale.add(clip + "（已不再调用）"));
        assertTrue("PA 里没有这些剪辑，拳师会干站着：" + missing, missing.isEmpty());
        assertTrue("白名单里这些已经补上或不用了，删掉：" + stale, stale.isEmpty());
    }

    /** 扫本仓源码：剪辑 ID → 第一处调用。 */
    private static Map<String, String> scan() throws IOException {
        Map<String, String> texts = new HashMap<>();
        Map<String, String> constants = new HashMap<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file);
                String owner = file.getFileName().toString().replace(".java", "");
                texts.put(owner, text);
                Matcher constant = CONSTANT.matcher(text);
                while (constant.find()) {
                    constants.put(owner + "." + constant.group(1), constant.group(2));
                }
            }
        }
        var clips = new TreeMap<String, String>();
        texts.forEach((owner, text) -> {
            collect(clips, GESTURE.matcher(text), owner, text, constants, "gesture_", ROBED);
            collect(clips, PLAY.matcher(text), owner, text, constants, "", "");
        });
        return clips;
    }

    private static void collect(Map<String, String> clips, Matcher call, String owner, String text,
                                Map<String, String> constants, String prefix, String suffix) {
        while (call.find()) {
            String name = resolve(call.group(1), owner, constants);
            assertTrue(owner + ":" + line(text, call.start()) + " 的动作名 " + call.group(1) + " 不是字符串常量，查不了", name != null);
            clips.putIfAbsent(prefix + name + suffix, owner + ":" + line(text, call.start()));
        }
    }

    private static String resolve(String argument, String owner, Map<String, String> constants) {
        if (argument.startsWith("\"")) {
            return argument.substring(1, argument.length() - 1);
        }
        return constants.get(argument.contains(".") ? argument : owner + "." + argument);
    }

    private static int line(String text, int offset) {
        return (int) text.substring(0, offset).chars().filter(c -> c == '\n').count() + 1;
    }
}
