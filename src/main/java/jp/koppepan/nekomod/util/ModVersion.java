package jp.koppepan.nekomod.util;

import net.fabricmc.loader.api.FabricLoader;

/**
 * fabric.mod.jsonのcustomフィールドに埋め込んだmod_version/minecraft_versionを読む。
 * jarファイル名用のproject.version(build.gradle参照)は"modVersion-mcVersion"を1本の文字列に
 * まとめてあるため、WatermarkやWindowTitleのような表示用途ではそちらをそのまま使わず、
 * こちらで個別に持っているbuild.gradleのprocessResourcesで展開した値を使う。
 */
public final class ModVersion {
    public static final String MOD = customValue("nekomod:mod_version");
    public static final String MC = customValue("nekomod:mc_version");

    private ModVersion() {}

    private static String customValue(String key) {
        return FabricLoader.getInstance()
                .getModContainer("nekomod")
                .map(c -> c.getMetadata())
                .filter(m -> m.containsCustomValue(key))
                .map(m -> m.getCustomValue(key).getAsString())
                .orElse("?");
    }
}
