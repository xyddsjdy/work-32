package cn.edu.hzpu.pianopocket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 直接读取仓库里的 13 个音源文件，核对“文件确实存在、格式与作业要求一致、基频等于键位表标注的音高”。
 * 这样评审不必听音频也能确认音源齐全且音高正确。
 */
public class KeySamplePitchTest {

    private static final File RAW_DIR = new File("src/main/res/raw");
    private static final File KEYS_JSON = new File("src/main/assets/keys.json");
    private static final Pattern ENTRY = Pattern.compile(
            "\"note\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"raw\"\\s*:\\s*\"([^\"]+)\"\\s*,"
                    + "\\s*\"hz\"\\s*:\\s*([0-9.]+)",
            Pattern.DOTALL);

    private static final int EXPECTED_RATE = 11025;
    private static final int EXPECTED_FILE_BYTES = 44144;
    private static final double TOLERANCE = 0.02;

    @Test
    public void thirteenSamplesExistWithExpectedFormat() throws IOException {
        List<Sample> samples = readKeyTable();
        assertEquals("keys.json 应描述 13 个键", 13, samples.size());

        for (Sample sample : samples) {
            File file = new File(RAW_DIR, sample.rawName + ".wav");
            assertTrue("仓库缺少音源：" + file.getPath(), file.isFile());
            assertEquals("音源长度应为 2 秒 11025Hz 单声道 16bit：" + file.getName(),
                    EXPECTED_FILE_BYTES, file.length());

            Wave wave = Wave.read(file);
            assertEquals("RIFF 容器：" + file.getName(), "RIFF", wave.riff);
            assertEquals("WAVE 格式：" + file.getName(), "WAVE", wave.wave);
            assertEquals("PCM 编码：" + file.getName(), 1, wave.audioFormat);
            assertEquals("单声道：" + file.getName(), 1, wave.channels);
            assertEquals("采样率：" + file.getName(), EXPECTED_RATE, wave.sampleRate);
            assertEquals("位深：" + file.getName(), 16, wave.bitsPerSample);
            assertEquals("时长应为 2 秒：" + file.getName(),
                    2.0, wave.durationSeconds(), 0.01);
        }
    }

    @Test
    public void everySampleMatchesKeyTablePitch() throws IOException {
        for (Sample sample : readKeyTable()) {
            Wave wave = Wave.read(new File(RAW_DIR, sample.rawName + ".wav"));
            double measured = wave.estimateFundamentalHz(0.25, 0.75, sample.hz);
            double cents = 1200 * Math.log(measured / sample.hz) / Math.log(2);
            System.out.println(String.format(Locale.CHINA,
                    "%s(%s) 标注 %.2fHz 实测 %.2fHz 偏差 %.0f音分",
                    sample.note, sample.rawName, sample.hz, measured, cents));
            assertEquals("音高不符：" + sample.note,
                    sample.hz, measured, sample.hz * TOLERANCE);
        }
    }

    private static List<Sample> readKeyTable() throws IOException {
        assertTrue("仓库缺少 assets/keys.json", KEYS_JSON.isFile());
        String json = new String(Files.readAllBytes(KEYS_JSON.toPath()), StandardCharsets.UTF_8);
        Matcher matcher = ENTRY.matcher(json);
        List<Sample> samples = new ArrayList<>();
        while (matcher.find()) {
            samples.add(new Sample(matcher.group(1), matcher.group(2),
                    Double.parseDouble(matcher.group(3))));
        }
        return samples;
    }

    private static final class Sample {
        final String note;
        final String rawName;
        final double hz;

        Sample(String note, String rawName, double hz) {
            this.note = note;
            this.rawName = rawName;
            this.hz = hz;
        }
    }

    /** 极简 WAV 解析 + 自相关基频估计，避免为一次校验引入第三方库。 */
    private static final class Wave {
        String riff;
        String wave;
        int audioFormat;
        int channels;
        int sampleRate;
        int bitsPerSample;
        short[] samples;

        static Wave read(File file) throws IOException {
            byte[] bytes = Files.readAllBytes(file.toPath());
            Wave wav = new Wave();
            wav.riff = ascii(bytes, 0);
            wav.wave = ascii(bytes, 8);

            int offset = 12;
            int dataOffset = -1;
            int dataLength = 0;
            while (offset + 8 <= bytes.length) {
                String chunkId = ascii(bytes, offset);
                int chunkSize = int32(bytes, offset + 4);
                if ("fmt ".equals(chunkId)) {
                    wav.audioFormat = int16(bytes, offset + 8);
                    wav.channels = int16(bytes, offset + 10);
                    wav.sampleRate = int32(bytes, offset + 12);
                    wav.bitsPerSample = int16(bytes, offset + 22);
                } else if ("data".equals(chunkId)) {
                    dataOffset = offset + 8;
                    dataLength = chunkSize;
                }
                offset += 8 + chunkSize + (chunkSize % 2);
            }
            assertTrue("缺少 data 块：" + file.getName(), dataOffset > 0);

            int count = dataLength / 2;
            short[] samples = new short[count];
            for (int i = 0; i < count; i++) {
                samples[i] = (short) int16(bytes, dataOffset + i * 2);
            }
            wav.samples = samples;
            return wav;
        }

        double durationSeconds() {
            return (double) samples.length / sampleRate;
        }

        /** 用归一化自相关在给定时间窗内找周期，抛物线插值细化滞后量；搜索范围限制在标注音高 ±25%。 */
        double estimateFundamentalHz(double fromSeconds, double toSeconds, double expectedHz) {
            int from = (int) (fromSeconds * sampleRate);
            int length = (int) ((toSeconds - fromSeconds) * sampleRate);
            int minLag = (int) Math.floor(sampleRate / (expectedHz * 1.25));
            int maxLag = (int) Math.ceil(sampleRate / (expectedHz * 0.8));
            double[] corr = new double[maxLag + 1];
            int bestLag = minLag;
            for (int lag = minLag; lag <= maxLag; lag++) {
                double dot = 0;
                double energyA = 0;
                double energyB = 0;
                for (int i = 0; i + lag < length; i++) {
                    double a = samples[from + i];
                    double b = samples[from + i + lag];
                    dot += a * b;
                    energyA += a * a;
                    energyB += b * b;
                }
                corr[lag] = (energyA <= 0 || energyB <= 0) ? 0 : dot / Math.sqrt(energyA * energyB);
                if (corr[lag] > corr[bestLag]) {
                    bestLag = lag;
                }
            }
            double refined = bestLag;
            if (bestLag > minLag && bestLag < maxLag) {
                double left = corr[bestLag - 1];
                double mid = corr[bestLag];
                double right = corr[bestLag + 1];
                double denominator = left - 2 * mid + right;
                if (denominator != 0) {
                    refined = bestLag + 0.5 * (left - right) / denominator;
                }
            }
            return sampleRate / refined;
        }

        private static String ascii(byte[] bytes, int offset) {
            return new String(bytes, offset, 4, StandardCharsets.US_ASCII);
        }

        private static int int16(byte[] bytes, int offset) {
            return (short) ((bytes[offset] & 0xFF) | (bytes[offset + 1] << 8));
        }

        private static int int32(byte[] bytes, int offset) {
            return (bytes[offset] & 0xFF)
                    | ((bytes[offset + 1] & 0xFF) << 8)
                    | ((bytes[offset + 2] & 0xFF) << 16)
                    | ((bytes[offset + 3] & 0xFF) << 24);
        }
    }
}
