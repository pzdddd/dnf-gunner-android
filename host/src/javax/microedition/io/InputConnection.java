package javax.microedition.io;

import java.io.InputStream;

public interface InputConnection extends Connection {
    InputStream openInputStream() throws java.io.IOException;

    void openDataInputStream() throws java.io.IOException;
}
