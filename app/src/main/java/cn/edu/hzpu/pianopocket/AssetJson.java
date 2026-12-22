package cn.edu.hzpu.pianopocket;

import android.content.Context;

import androidx.annotation.NonNull;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** 按 UTF-8 读取 assets 下的 JSON 文本。 */
public final class AssetJson {

    private AssetJson() {
    }

    @NonNull
    public static String read(@NonNull Context context, @NonNull String assetName) throws IOException {
        StringBuilder builder = new StringBuilder();
        try (InputStream input = context.getAssets().open(assetName);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(input, StandardCharsets.UTF_8))) {
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                builder.append(buffer, 0, read);
            }
        }
        return builder.toString();
    }
}
