package javax.wireless.messaging;

import java.io.IOException;
import java.io.InterruptedIOException;

/** JSR-205 垫层：短信/彩信接口（原支付功能早已失效）。 */
public interface MessageConnection extends javax.microedition.io.Connection {
    String TEXT_MESSAGE = "text";
    String BINARY_MESSAGE = "binary";

    Message newMessage(String type);

    Message newMessage(String type, String address);

    void send(Message msg) throws IOException, InterruptedIOException;

    Message receive() throws IOException, InterruptedIOException;

    void setMessageListener(MessageListener listener) throws IOException;

    int numberOfSegments(Message msg);
}
