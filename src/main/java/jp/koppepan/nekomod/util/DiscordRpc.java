package jp.koppepan.nekomod.util;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Discord Rich Presence をIPC（名前付きパイプ / Unixソケット）で送る最小実装。
 * 外部ライブラリなし。SET_ACTIVITYだけ使う。
 */
public class DiscordRpc {

    private static final String CLIENT_ID = "1585172138636349484";

    private InputStream in;
    private OutputStream out;
    private Runnable closeAction;

    public boolean isConnected() {
        return out != null;
    }

    /** Discordクライアントに接続してハンドシェイクする。失敗したらfalse。 */
    public boolean connect() {
        disconnect();
        for (int i = 0; i < 10; i++) {
            try {
                openPipe(i);
                send(0, "{\"v\":1,\"client_id\":\"" + CLIENT_ID + "\"}");
                String response = receive();
                if (response != null && response.contains("READY")) {
                    return true;
                }
                disconnect();
            } catch (IOException e) {
                disconnect();
            }
        }
        return false;
    }

    private void openPipe(int index) throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            RandomAccessFile pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + index, "rw");
            in = new InputStream() {
                @Override public int read() throws IOException { return pipe.read(); }
                @Override public int read(byte[] b, int off, int len) throws IOException { return pipe.read(b, off, len); }
            };
            out = new OutputStream() {
                @Override public void write(int b) throws IOException { pipe.write(b); }
                @Override public void write(byte[] b, int off, int len) throws IOException { pipe.write(b, off, len); }
            };
            closeAction = () -> {
                try { pipe.close(); } catch (IOException ignored) {}
            };
        } else {
            String[] dirs = {
                System.getenv("XDG_RUNTIME_DIR"),
                System.getenv("TMPDIR"),
                System.getenv("TMP"),
                System.getenv("TEMP"),
                "/tmp"
            };
            IOException last = null;
            for (String dir : dirs) {
                if (dir == null || dir.isEmpty()) continue;
                File socket = new File(dir, "discord-ipc-" + index);
                if (!socket.exists()) continue;
                try {
                    SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
                    channel.connect(UnixDomainSocketAddress.of(socket.getAbsolutePath()));
                    in = Channels.newInputStream(channel);
                    out = Channels.newOutputStream(channel);
                    closeAction = () -> {
                        try { channel.close(); } catch (IOException ignored) {}
                    };
                    return;
                } catch (IOException e) {
                    last = e;
                }
            }
            throw last != null ? last : new IOException("discord ipc socket not found");
        }
    }

    /** アクティビティを更新する。details/stateはnull可。 */
    public boolean setActivity(String details, String state, long startEpochSeconds, boolean buttons) {
        if (!isConnected()) return false;
        StringBuilder activity = new StringBuilder("{");
        activity.append("\"details\":\"").append(escape(details)).append("\"");
        if (state != null) {
            activity.append(",\"state\":\"").append(escape(state)).append("\"");
        }
        activity.append(",\"timestamps\":{\"start\":").append(startEpochSeconds).append("}");
        activity.append(",\"assets\":{\"large_image\":\"icon\",\"large_text\":\"NekoMod\"}");
        if (buttons) {
            activity.append(",\"buttons\":[")
                .append("{\"label\":\"Download\",\"url\":\"https://koppepandayooo.github.io/koppepandayo/nekomod/\"},")
                .append("{\"label\":\"GitHub\",\"url\":\"https://github.com/koppepandayooo/NekoMod\"}")
                .append("]");
        }
        activity.append("}");
        String json = "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + ProcessHandle.current().pid()
            + ",\"activity\":" + activity + "},\"nonce\":\"" + UUID.randomUUID() + "\"}";
        try {
            send(1, json);
            receive();
            return true;
        } catch (IOException e) {
            disconnect();
            return false;
        }
    }

    public void disconnect() {
        if (closeAction != null) {
            closeAction.run();
            closeAction = null;
        }
        in = null;
        out = null;
    }

    private void send(int opcode, String json) throws IOException {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(opcode).putInt(payload.length);
        out.write(header.array());
        out.write(payload);
        out.flush();
    }

    private String receive() throws IOException {
        byte[] headerBytes = readFully(8);
        if (headerBytes == null) return null;
        ByteBuffer header = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN);
        header.getInt(); // opcode
        int length = header.getInt();
        if (length < 0 || length > 1_000_000) throw new IOException("bad frame length");
        byte[] payload = readFully(length);
        return payload == null ? null : new String(payload, StandardCharsets.UTF_8);
    }

    private byte[] readFully(int length) throws IOException {
        byte[] buffer = new byte[length];
        int read = 0;
        while (read < length) {
            int n = in.read(buffer, read, length - read);
            if (n < 0) return null;
            read += n;
        }
        return buffer;
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
