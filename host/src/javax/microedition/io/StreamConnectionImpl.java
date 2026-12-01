package javax.microedition.io;

import java.io.InputStream;
import java.io.OutputStream;

final class StreamConnectionImpl implements StreamConnection, ContentConnection {
    final InputStream in;
    final OutputStream out;

    StreamConnectionImpl(InputStream in) {
        this.in = in;
        this.out = null;
    }

    StreamConnectionImpl(InputStream in, OutputStream out) {
        this.in = in;
        this.out = out;
    }

    public InputStream openInputStream() {
        return in;
    }

    public OutputStream openOutputStream() {
        return out;
    }

    public void openDataInputStream() {
    }

    public void openDataOutputStream() {
    }

    public String getType() {
        return null;
    }

    public String getEncoding() {
        return null;
    }

    public long getLength() {
        return -1;
    }

    public void close() {
        try {
            if (in != null) in.close();
            if (out != null) out.close();
        } catch (Exception ignored) {
        }
    }
}
