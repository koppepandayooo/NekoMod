package jp.koppepan.nekomod.util;

import jp.koppepan.nekomod.features.modules.Module;
import jp.koppepan.nekomod.features.modules.client.Interface;
import jp.koppepan.nekomod.manager.ModuleManager;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * OSウィンドウのアイコンをNekoModのアイコンに差し替える。ON/OFFはInterfaceモジュールの
 * windowIcon設定。OFFに戻したらバニラのアイコンへ戻す。
 * バニラのアイコン画像は本番のクライアントjarにしか入っていないため、
 * 開発環境（runClient）ではOFFにしても戻らない。
 */
public final class WindowIcon {
    private static final String ICON_ROOT = "assets/nekomod/icons/window/";
    private static final int[] ICON_SIZES = {16, 32, 48, 128, 256};

    private static Boolean appliedState = null;

    private WindowIcon() {}

    /** 毎tick呼ばれる。設定が変わった時だけアイコンを差し替える。 */
    public static void update() {
        Module m = ModuleManager.INSTANCE.getModuleByName("Interface");
        if (!(m instanceof Interface iface)) return;
        boolean enabled = iface.windowIcon.getValue();
        if (appliedState != null && appliedState == enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getWindow() == null) return;
        boolean ok = enabled ? applyIcon(mc.getWindow().getHandle()) : applyVanillaIcon(mc);
        if (ok) appliedState = enabled;
    }

    private static boolean applyVanillaIcon(MinecraftClient mc) {
        try (InputStream icon16 = resource("icons/icon_16x16.png");
             InputStream icon32 = resource("icons/icon_32x32.png")) {
            mc.getWindow().setIcon(icon16, icon32);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean applyIcon(long windowHandle) {
        if (windowHandle == 0L) return false;
        List<ByteBuffer> buffers = new ArrayList<>(ICON_SIZES.length);
        GLFWImage.Buffer icons = GLFWImage.malloc(ICON_SIZES.length);
        try {
            for (int i = 0; i < ICON_SIZES.length; i++) {
                int size = ICON_SIZES[i];
                BufferedImage image;
                try (InputStream stream = resource(ICON_ROOT + "icon_" + size + "x" + size + ".png")) {
                    image = ImageIO.read(stream);
                }
                if (image == null) return false;
                ByteBuffer pixels = MemoryUtil.memAlloc(image.getWidth() * image.getHeight() * 4);
                buffers.add(pixels);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int argb = image.getRGB(x, y);
                        pixels.put((byte) (argb >> 16));
                        pixels.put((byte) (argb >> 8));
                        pixels.put((byte) argb);
                        pixels.put((byte) (argb >> 24));
                    }
                }
                pixels.flip();
                icons.position(i);
                icons.width(image.getWidth());
                icons.height(image.getHeight());
                icons.pixels(pixels);
            }
            GLFW.glfwSetWindowIcon(windowHandle, icons.position(0));
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            buffers.forEach(MemoryUtil::memFree);
            icons.free();
        }
    }

    private static InputStream resource(String path) throws IOException {
        InputStream stream = WindowIcon.class.getClassLoader().getResourceAsStream(path);
        if (stream == null) throw new IOException("Missing resource: " + path);
        return stream;
    }
}
