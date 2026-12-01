package javax.wireless.messaging;

import java.util.Date;

public interface Message {
    String getAddress();

    void setAddress(String addr);

    Date getTimestamp();

    String getPayloadText();

    void setPayloadText(String text);

    byte[] getPayloadData();

    void setPayloadData(byte[] data);
}
