package cn.edu.hzpu.pianopocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 核对键位表里每个 raw 名字都能解析到真实的 R.raw 常量：13 个音源在编译期就绑定了，
 * 少一个文件编译期就会报错，这里再确认 13 条映射互不重复。
 */
public class KeyTableResolveTest {

    private static final Pattern ENTRY = Pattern.compile(
            "\"note\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"raw\"\\s*:\\s*\"([^\"]+)\"",
            Pattern.DOTALL);

    @Test
    public void everyKeyMapsToDistinctRawResource() throws IOException {
        File keys = new File("src/main/assets/keys.json");
        assertTrue("仓库缺少 assets/keys.json", keys.isFile());
        String json = new String(Files.readAllBytes(keys.toPath()), StandardCharsets.UTF_8);

        Matcher matcher = ENTRY.matcher(json);
        Set<Integer> ids = new HashSet<>();
        int count = 0;
        while (matcher.find()) {
            String note = matcher.group(1);
            String rawName = matcher.group(2);
            int resId = KeyTable.rawResIdOf(rawName);
            assertTrue("键位表里的音源没有对应资源：" + note + " / " + rawName, resId != 0);
            ids.add(resId);
            count++;
        }
        assertEquals("键位表应有 13 个音源", 13, count);
        assertEquals("13 个音源应指向 13 个不同资源", 13, ids.size());
    }

    @Test
    public void unknownNameFallsBackToZero() {
        assertEquals(0, KeyTable.rawResIdOf("key_h4"));
    }
}
