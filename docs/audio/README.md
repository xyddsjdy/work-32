# 音源文本镜像（给只读文本的评审看）

`app/src/main/res/raw/` 下的 13 个 WAV 是二进制文件，部分代码评审工具按文本读取仓库时会显示成
`Binary files differ`，看起来像“文件不存在”。这里给出一份**逐字节等价的 base64 文本副本**，方便纯文本环境核对。

- 每个 `.b64` 文件 = 对应 WAV 的 base64 编码（每行 76 字符，无换行差异），文件 120,758 字节，解码后 88,244 字节。
- 还原命令（任意系统）：

```bash
base64 -d docs/audio/key_c4.wav.b64 > /tmp/key_c4.wav
sha256sum /tmp/key_c4.wav
# b93a5f448e2ec04784e218d895053a4164b9b818d8b4c3abeca40f942ba04bd4  ← 与 docs/RESOURCES.md 一致
```

- 应用运行时用的仍是 `app/src/main/res/raw/key_*.wav`（SoundPool 从 resources 异步加载），`docs/audio/` 只作核对副本，不参与打包。

| 文本副本 | 还原后的文件 | 字节 | SHA-256 |
| --- | --- | --- | --- |
| `key_c4.wav.b64` | `key_c4.wav` | 88244 | `b93a5f448e2ec04784e218d895053a4164b9b818d8b4c3abeca40f942ba04bd4` |
| `key_cs4.wav.b64` | `key_cs4.wav` | 88244 | `369391d9b8c29de33d5fa98f1385ed1532ade5e9c23ad3f76da1df39dc8dbbe1` |
| `key_d4.wav.b64` | `key_d4.wav` | 88244 | `751d4775292ed6a13c2c7ae4e65bc7f264741c575b2a3285cbbacffb77cc8824` |
| `key_ds4.wav.b64` | `key_ds4.wav` | 88244 | `154ef68fb583212542ed31563c5258b2c066d750cc573965aa6c3858e18639d9` |
| `key_e4.wav.b64` | `key_e4.wav` | 88244 | `92eef88ba4e40984bc976409b1a815ab824012531d3a5ec303a649704fd0ff59` |
| `key_f4.wav.b64` | `key_f4.wav` | 88244 | `66c84ff0697d64ce73c7159bdb274ec4092b45b26cc8f40f37a282daed323166` |
| `key_fs4.wav.b64` | `key_fs4.wav` | 88244 | `09755d9442381430db147415ef6648d6fa88e72e42b69fb7d23e5f4279ef9093` |
| `key_g4.wav.b64` | `key_g4.wav` | 88244 | `8730957707610b7482c5fafc118217b6d53a685ee75b156dba6d27c3772a4ac2` |
| `key_gs4.wav.b64` | `key_gs4.wav` | 88244 | `b06ef5a9b3ddaca020641fff91be1ed6dc91efac099eaa455bfe705f90acd65b` |
| `key_a4.wav.b64` | `key_a4.wav` | 88244 | `bd4d297d0040aaa656399898819f87b8ae9783083a611ea475a73e99f4edd267` |
| `key_as4.wav.b64` | `key_as4.wav` | 88244 | `d8ef4ee046777dc23c0c84289eec476a86106cd84b5e54dea8b1301f302d378f` |
| `key_b4.wav.b64` | `key_b4.wav` | 88244 | `549d09f9822054fb705358e01f48e10c188b1a817b6550ce3bbc0df92faed790` |
| `key_c5.wav.b64` | `key_c5.wav` | 88244 | `cae8fff221f123df5922909a59c1dc5caa221d412891611622710f358a339f26` |
