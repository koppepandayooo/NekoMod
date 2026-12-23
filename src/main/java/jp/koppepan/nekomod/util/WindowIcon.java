package jp.koppepan.nekomod.util;

import com.mojang.blaze3d.platform.IconSet;
import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.InputStream;

/**
 * OSウィンドウのアイコンをNekoModのアイコンに差し替える。ON/OFFはInterfaceモジュールの
 * windowIcon設定。OFFに戻したらバニラのアイコンへ戻す。
 * 26.4ではWindow#setIcon(PackMetadataResources, IconSet)がアイコン読み込み口なので、
 * クラスパス上のPNGを返すだけのPackMetadataResourcesを渡す。
 */
public final class WindowIcon {
    private static Boolean appliedState = null;

    private WindowIcon() {}

    /** 毎tick呼ばれる。設定が変わった時だけアイコンを差し替える。 */
    public static void update() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface iface)) return;
        boolean enabled = iface.windowIcon.getValue();
        if (appliedState != null && appliedState == enabled) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) return;
        try {
            IconSet iconSet = SharedConstants.getCurrentVersion().stable()
                    ? IconSet.RELEASE : IconSet.SNAPSHOT;
            if (enabled) {
                mc.getWindow().setIcon(new ClasspathIcons("assets/nekomod/icons/window/"), iconSet);
            } else {
                // バニラのアイコンはクラスパスに無いので、vanillaパック自体を渡して戻す。
                // vanillaパックは2つある（データ用とリソース用）。アイコンを持つ後ろの方を使う。
                PackMetadataResources vanilla = mc.getResourceManager().listPacks()
                        .filter(pack -> "vanilla".equals(pack.location().id()))
                        .reduce((first, second) -> second).orElse(null);
                if (vanilla == null) return;
                mc.getWindow().setIcon(vanilla, iconSet);
            }
            appliedState = enabled;
        } catch (Throwable ignored) {
            // 次のtickで再試行する。
        }
    }

    /** getRootResource("icons", "icon_16x16.png")等をクラスパスのPNGへ読み替えるだけの実装。 */
    private record ClasspathIcons(String root) implements PackMetadataResources {
        @Override
        public PackLocationInfo location() {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            String fileName = path[path.length - 1];
            return () -> {
                InputStream stream = WindowIcon.class.getClassLoader()
                        .getResourceAsStream(root + fileName);
                if (stream == null) throw new java.io.IOException("Missing icon: " + root + fileName);
                return stream;
            };
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionType<T> type) {
            return null;
        }

        @Override
        public void close() {
        }
    }
}
