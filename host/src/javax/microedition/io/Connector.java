package javax.microedition.io;

import java.io.IOException;

/** 网络垫层：原服早已下线，所有连接立即优雅失败。 */
public final class Connector {
    public static final int READ = 1;
    public static final int WRITE = 2;
    public static final int READ_WRITE = 3;

    public static Connection open(String name) throws IOException {
        throw new ConnectionNotFoundException("offline: " + name);
    }

    public static Connection open(String name, int mode) throws IOException {
        return open(name);
    }

    public static Connection open(String name, int mode, boolean timeouts) throws IOException {
        return open(name);
    }

    public static javax.microedition.io.InputConnection openInputStream(java.io.InputStream in) {
        return new StreamConnectionImpl(in);
    }

    public static javax.microedition.io.OutputConnection openOutputStream(java.io.OutputStream out) {
        return new StreamConnectionImpl(null, out);
    }
}
